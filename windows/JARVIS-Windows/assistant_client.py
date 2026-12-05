import json
import urllib.error
import urllib.parse
import urllib.request


class AssistantClient:
    def __init__(self, endpoint: str, token: str):
        self.endpoint = self._validate_endpoint(endpoint)
        self.token = token

    @staticmethod
    def _validate_endpoint(raw: str) -> str:
        parsed = urllib.parse.urlparse(raw.strip())
        if parsed.scheme != "https" or not parsed.hostname:
            raise ValueError("Enter a valid HTTPS JARVIS backend URL.")
        if parsed.username or parsed.password or parsed.query or parsed.fragment:
            raise ValueError("The backend URL cannot include credentials, query parameters, or fragments.")
        host = parsed.hostname.lower()
        if host in {"localhost", "127.0.0.1", "::1"} or host.endswith((".local", ".localhost")):
            raise ValueError("The backend must use a public HTTPS hostname.")
        if parsed.port not in (None, 443):
            raise ValueError("Only standard HTTPS port 443 is supported.")
        return raw.strip().rstrip("/")

    def complete(self, messages):
        if not self.token:
            raise ValueError("Set the JARVIS backend access token in the side panel first.")
        url = self.endpoint
        if not url.endswith("/chat/completions"):
            url += "/chat/completions"
        body = json.dumps({"messages": messages[-12:], "stream": False}).encode("utf-8")
        request = urllib.request.Request(
            url, data=body, method="POST",
            headers={"Authorization": "Bearer " + self.token, "Content-Type": "application/json", "Accept": "application/json"},
        )
        class NoRedirect(urllib.request.HTTPRedirectHandler):
            def redirect_request(self, request, file_pointer, code, message, headers, new_url):
                raise urllib.error.HTTPError(request.full_url, code, "Backend redirects are not allowed.", headers, file_pointer)
        try:
            opener = urllib.request.build_opener(NoRedirect)
            with opener.open(request, timeout=60) as response:
                raw = response.read(1_000_000).decode("utf-8")
        except urllib.error.HTTPError as error:
            detail = error.read(500).decode("utf-8", errors="replace")
            raise RuntimeError(f"JARVIS backend returned HTTP {error.code}: {detail}") from error
        except urllib.error.URLError as error:
            raise RuntimeError(f"Could not reach the JARVIS backend: {error.reason}") from error
        result = json.loads(raw)
        return result["choices"][0]["message"]["content"].strip()

