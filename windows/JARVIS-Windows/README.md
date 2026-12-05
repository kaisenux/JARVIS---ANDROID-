# JARVIS for Windows

JARVIS Windows is a native desktop companion built with Python's Windows Tk UI. It connects to the JARVIS HTTPS Worker; keep your OpenAI provider key in the Worker secret, never in this app.

## Build

On Windows with Python 3.12:

```powershell
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python -m PyInstaller --noconfirm --clean --onefile --windowed --name JARVIS-Windows --collect-all pyautogui --collect-all PIL app.py
```

The executable is `dist/JARVIS-Windows.exe`.

## Setup

1. Deploy the existing `backend/worker` using its README.
2. Set the Worker's OpenAI API key and installation token as server secrets.
3. In JARVIS Windows, paste the Worker URL and installation token.
4. Choose the folder JARVIS may use as its file workspace.

The access token is encrypted using Windows DPAPI for the current Windows account. Paid AI requests are off by default and require a session opt-in. Chat messages and any approved file contents are sent to the configured Worker. Conversation history is kept in memory for the current session only. AI usage may incur provider or hosting charges.

## Local actions and permissions

The assistant can request one action at a time. JARVIS shows the exact arguments and waits for one-time approval before each file listing/read, file creation/deletion, app launch, PowerShell command, mouse click, or typed text. File tools stay inside the chosen workspace; writes create new files only, and deletes affect one file only. PowerShell runs as the current signed-in user without elevation. Keep the approval dialog visible and inspect every command and target before approving.

JARVIS does not run in the background, install itself at startup, bypass Windows permissions, or elevate itself. Screen previews remain local; the current backend does not support image input, so the AI cannot interpret screenshots yet.

