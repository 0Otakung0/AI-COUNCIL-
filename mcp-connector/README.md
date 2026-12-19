# AI COUNCIL MCP Connector

This service provides one simple capability: a ChatGPT MCP client can send a text message to the AI COUNCIL Android app. The app polls the connector while it is open and adds received text to its meeting transcript.

## MCP tools

- `send_message_to_council` — send a plain text message to the Android app.
- `ask_council` — alias that sends a topic/message to the same room inbox.
- `get_council_status` — report connector health and queued message count.

A successful tool response means the message was queued by the connector. It is not proof that the Android app has received it yet.

## Deploy the connector

Deploy this Node.js service to a public HTTPS Node 20+ host that you control. The host must keep the process running.

Set these environment variables on the host:

- `MCP_ACCESS_TOKEN`: long random bearer token used by the MCP client.
- `COUNCIL_DEVICE_TOKEN`: a different long random bearer token entered in the Android app's Settings.
- `PORT`: optional; hosting platforms usually provide this.

Generate separate tokens, for example with `openssl rand -hex 32`. Never commit tokens to GitHub or share them in public.

Install and run:

```bash
cd mcp-connector
npm install
npm run build
npm start
```

Health check: `GET /health`

MCP endpoint: `https://YOUR-HOST/mcp`

## Connect the Android app

1. Install a build that contains the bridge polling feature.
2. Open AI COUNCIL → Settings.
3. Under **เชื่อมต่อ ChatGPT → AI COUNCIL**, enter the public base URL (no trailing slash) and the `COUNCIL_DEVICE_TOKEN`.
4. Save settings and leave the app open. It polls every three seconds while in the foreground.

The Android app calls:

- `GET /bridge/poll` with `Authorization: Bearer COUNCIL_DEVICE_TOKEN`
- `POST /bridge/ack` with the received message ID and the same authorization header.

## Connect ChatGPT

Add the deployed MCP endpoint to an MCP-capable ChatGPT client using the `MCP_ACCESS_TOKEN`. The MCP server exposes `send_message_to_council`. If the ChatGPT account/client cannot add custom MCP servers, this connector cannot be invoked from that client until the feature is available there.

## Delivery limitations

- The message queue is in memory. Messages are lost if the connector process restarts before delivery.
- The Android app must be open in the foreground; background delivery is not implemented.
- This is one-way message delivery only. The connector does not read meeting replies or transcripts.
- Tool calls do not automatically start an AI Council meeting; they place the text in the room transcript.
- Use HTTPS for any public deployment. Do not expose the bridge endpoints without the device bearer token.
