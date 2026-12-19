# AI COUNCIL MCP Connector

A Streamable HTTP MCP server that exposes AI COUNCIL as tools for an MCP-compatible client.

## Tools
- `get_council_status` — GET `/api/status`
- `list_council_members` — GET `/api/members`
- `ask_council` — POST `/api/meetings` with `{ "topic": "...", "source": "mcp" }`
- `get_meeting_result` — GET `/api/meetings/:meeting_id`

## Important integration status

This connector is the MCP-facing service, **not yet a complete end-to-end integration with the Android APK**. The Android app currently has an outbound MCP client; it does not yet expose the authenticated HTTP API listed below. The Android-side API/bridge must be implemented and tested before `ask_council` can start a real meeting in the phone app.

Do not point this connector at an arbitrary URL. Configure it only with the trusted AI COUNCIL backend you control.

## Run locally

Requires Node.js 20+.

```bash
cd mcp-connector
npm install
MCP_ACCESS_TOKEN="$(openssl rand -hex 32)" \
COUNCIL_API_URL="http://127.0.0.1:8765" \
npm run dev
```

The MCP endpoint is `http://localhost:8787/mcp`; health check is `/health`.

## Environment
| Variable | Required | Purpose |
|---|---:|---|
| `PORT` | No | Listen port (default 8787) |
| `MCP_ACCESS_TOKEN` | Yes | Bearer token required by MCP endpoint |
| `COUNCIL_API_URL` | Yes | Base URL of the AI COUNCIL bridge API |
| `COUNCIL_API_TOKEN` | No | Bearer token forwarded to the bridge API |

## Security
- Keep both tokens private; never commit them or paste them into source control.
- Expose the service only over HTTPS when used outside localhost.
- Use a long random MCP access token and rotate it if disclosed.
- The server limits JSON request bodies and upstream request duration.
- The connector does not expose arbitrary URL fetching or shell execution.
- MCP tool calls can trigger meetings and provider usage; only connect trusted clients.

## Expected bridge API contract
The Android/backend bridge must implement these JSON endpoints:
- `GET /api/status` → `{ "ready": true, ... }`
- `GET /api/members` → `{ "members": [...] }`
- `POST /api/meetings` body `{ "topic": string, "source": "mcp" }` → `{ "meeting_id": string, "status": "queued" | "running" | "completed" }`
- `GET /api/meetings/:meeting_id` → `{ "meeting_id": string, "status": string, "transcript"?: string, "result"?: string }`

A queued response is not proof that a meeting completed. Clients should poll `get_meeting_result` until a terminal status is returned.
