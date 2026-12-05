import os
import shutil
import subprocess
import time
from pathlib import Path

MAX_TEXT_BYTES = 64_000
MAX_OUTPUT_CHARS = 20_000


def resolve_workspace_path(root: str, relative: str) -> Path:
    base = Path(root).expanduser().resolve(strict=True)
    target = (base / relative).resolve(strict=False)
    try:
        target.relative_to(base)
    except ValueError as error:
        raise ValueError("Path must stay inside the selected JARVIS workspace.") from error
    if target == base:
        raise ValueError("Choose a file inside the selected workspace.")
    return target


def _is_reparse(path: Path) -> bool:
    try:
        return bool(path.lstat().st_file_attributes & 0x400)
    except (OSError, AttributeError):
        return path.is_symlink()


def list_files(root: str, query: str = "", limit: int = 40):
    base = Path(root).resolve(strict=True)
    query = query.strip().casefold()
    found = []
    visited = 0
    for current, dirs, files in os.walk(base, topdown=True, followlinks=False):
        current_path = Path(current)
        dirs[:] = [name for name in dirs if not name.startswith(".") and not _is_reparse(current_path / name)]
        for name in files:
            visited += 1
            if visited > 5000:
                return {"files": found, "truncated": True, "scanned": visited}
            path = current_path / name
            relative = path.relative_to(base).as_posix()
            if query and query not in name.casefold() and query not in relative.casefold():
                continue
            try:
                size = path.stat().st_size
            except OSError:
                continue
            found.append({"path": relative, "bytes": size})
            if len(found) >= min(max(limit, 1), 100):
                return {"files": found, "truncated": True, "scanned": visited}
    return {"files": found, "truncated": visited > len(found), "scanned": visited}


def read_file(root: str, relative: str):
    path = resolve_workspace_path(root, relative)
    if _is_reparse(path) or not path.is_file():
        raise ValueError("The requested path is not a regular file.")
    if path.stat().st_size > MAX_TEXT_BYTES:
        raise ValueError("Files over 64 KB are not sent to the assistant.")
    try:
        return path.read_text(encoding="utf-8")
    except UnicodeDecodeError as error:
        raise ValueError("This file is not UTF-8 text and cannot be sent to the assistant.") from error


def write_file(root: str, relative: str, content: str):
    if len(content.encode("utf-8")) > MAX_TEXT_BYTES:
        raise ValueError("Writes are limited to 64 KB.")
    path = resolve_workspace_path(root, relative)
    if path.exists():
        raise ValueError("JARVIS only creates new files; it will not overwrite an existing file.")
    if not path.parent.is_dir():
        raise ValueError("The parent folder must already exist.")
    temporary = path.with_name(path.name + ".jarvis-tmp")
    try:
        with temporary.open("x", encoding="utf-8", newline="") as stream:
            stream.write(content)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, path)
    finally:
        try:
            temporary.unlink(missing_ok=True)
        except OSError:
            pass
    return f"Created {path.relative_to(Path(root).resolve())}."


def delete_file(root: str, relative: str):
    path = resolve_workspace_path(root, relative)
    if _is_reparse(path) or not path.is_file():
        raise ValueError("JARVIS only deletes regular files, not folders or links.")
    path.unlink()
    return f"Deleted {relative}. This deletion cannot be undone by JARVIS."


def launch_app(target: str, workspace: str):
    target = target.strip()
    if not target:
        raise ValueError("Enter an app name or path.")
    candidate = Path(target).expanduser()
    if candidate.is_absolute() or "/" in target or "\\" in target:
        if not candidate.exists():
            raise ValueError("That app or file path does not exist.")
        os.startfile(str(candidate))
        return f"Opened {candidate}."
    executable = shutil.which(target)
    if not executable:
        raise ValueError("That app is not on PATH. Provide its full path instead.")
    subprocess.Popen([executable], cwd=workspace, close_fds=True)
    return f"Launched {target}."


def run_powershell(command: str, workspace: str):
    if not command.strip() or len(command) > 4_000:
        raise ValueError("Enter a PowerShell command under 4,000 characters.")
    result = subprocess.run(
        ["powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", command],
        cwd=workspace, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60,
        creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
    )
    output = (result.stdout + ("\n" + result.stderr if result.stderr else "")).strip()
    return {"exit_code": result.returncode, "output": output[:MAX_OUTPUT_CHARS], "truncated": len(output) > MAX_OUTPUT_CHARS}


def click_screen(x: int, y: int):
    if not (0 <= x <= 10000 and 0 <= y <= 10000):
        raise ValueError("Screen coordinates are out of bounds.")
    import pyautogui
    width, height = pyautogui.size()
    if x >= width or y >= height:
        raise ValueError(f"Coordinates must be within {width} by {height} pixels.")
    pyautogui.click(x, y, _pause=False)
    return f"Clicked at screen position ({x}, {y})."


def type_text(text: str):
    if not text or len(text) > 1000:
        raise ValueError("Text entry must contain 1–1,000 characters.")
    if not text.isascii():
        raise ValueError("Keyboard typing currently supports basic ASCII text only.")
    import pyautogui
    pyautogui.write(text, interval=0.01, _pause=False)
    return f"Typed {len(text)} characters into the currently focused window."


def capture_screen():
    import pyautogui
    return pyautogui.screenshot()

