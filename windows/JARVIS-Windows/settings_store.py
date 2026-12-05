import json
import os
from pathlib import Path

from dpapi_store import protect, unprotect

APP_DIR = Path(os.environ.get("APPDATA", str(Path.home()))) / "JARVIS-Windows"
SETTINGS_FILE = APP_DIR / "settings.json"


def load_settings():
    APP_DIR.mkdir(parents=True, exist_ok=True)
    try:
        data = json.loads(SETTINGS_FILE.read_text(encoding="utf-8"))
        token = unprotect(data.get("token_dpapi", ""))
        return {
            "endpoint": data.get("endpoint", ""),
            "token": token,
            "workspace": data.get("workspace", str(Path.home())),
        }
    except (OSError, ValueError, json.JSONDecodeError):
        return {"endpoint": "", "token": "", "workspace": str(Path.home())}


def save_settings(endpoint: str, token: str, workspace: str):
    APP_DIR.mkdir(parents=True, exist_ok=True)
    payload = {
        "endpoint": endpoint.strip().rstrip("/"),
        "token_dpapi": protect(token),
        "workspace": workspace,
    }
    SETTINGS_FILE.write_text(json.dumps(payload, indent=2), encoding="utf-8")

