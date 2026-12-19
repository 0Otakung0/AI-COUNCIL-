import express, { type Request, type Response, type NextFunction } from "express";
import { randomUUID, timingSafeEqual } from "node:crypto";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { z } from "zod";

const PORT = Number(process.env.PORT ?? 8787);
const MCP_TOKEN = process.env.MCP_ACCESS_TOKEN ?? "";
const COUNCIL_DEVICE_TOKEN = process.env.COUNCIL_DEVICE_TOKEN ?? "";
const pendingMessages: Array<{ id: string; text: string; created_at: string }> = [];

if (!MCP_TOKEN) throw new Error("MCP_ACCESS_TOKEN is required.");
if (!COUNCIL_DEVICE_TOKEN) throw new Error("COUNCIL_DEVICE_TOKEN is required.");

const app = express();
app.use(express.json({ limit: "256kb" }));

function safeEqual(a: string, b: string): boolean {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  return left.length === right.length && timingSafeEqual(left, right);
}

function bearer(req: Request): string {
  const header = req.header("authorization") ?? "";
  return header.startsWith("Bearer ") ? header.slice(7) : "";
}

function authenticate(req: Request, res: Response, next: NextFunction) {
  if (!bearer(req) || !safeEqual(bearer(req), MCP_TOKEN)) {
    res.status(401).json({ error: "Unauthorized" });
    return;
  }
  next();
}

function authenticateDevice(req: Request, res: Response, next: NextFunction) {
  if (!bearer(req) || !safeEqual(bearer(req), COUNCIL_DEVICE_TOKEN)) {
    res.status(401).json({ error: "Unauthorized device" });
    return;
  }
  next();
}

function enqueue(text: string) {
  const item = { id: randomUUID(), text, created_at: new Date().toISOString() };
  if (pendingMessages.length >= 100) pendingMessages.shift();
  pendingMessages.push(item);
  return item;
}

function createMcpServer() {
  const server = new McpServer({ name: "ai-council-connector", version: "0.2.0" });

  server.tool("send_message_to_council", "Send a text message into the AI COUNCIL Android room. It will appear in the app transcript; it does not automatically start an AI meeting.", {
    message: z.string().min(1).max(8000).describe("Text to deliver to the AI COUNCIL room"),
  }, async ({ message }) => {
    const item = enqueue(message);
    return { content: [{ type: "text", text: JSON.stringify({ accepted: true, message_id: item.id, delivery: "queued" }) }] };
  });

  server.tool("ask_council", "Send a topic or message into the AI COUNCIL Android room. The text appears in the transcript.", {
    topic: z.string().min(1).max(8000).describe("Text to deliver to the AI COUNCIL room"),
  }, async ({ topic }) => {
    const item = enqueue(topic);
    return { content: [{ type: "text", text: JSON.stringify({ accepted: true, message_id: item.id, delivery: "queued" }) }] };
  });

  server.tool("get_council_status", "Check connector status and queued message count.", {}, async () => ({
    content: [{ type: "text", text: JSON.stringify({ ready: true, pending_messages: pendingMessages.length }) }],
  }));

  return server;
}

app.get("/health", (_req, res) => res.json({ ok: true, service: "ai-council-mcp-connector" }));

app.get("/bridge/poll", authenticateDevice, (_req, res) => {
  res.setHeader("Cache-Control", "no-store");
  res.json({ message: pendingMessages[0] ?? null });
});

app.post("/bridge/ack", authenticateDevice, (req, res) => {
  const id = typeof req.body?.id === "string" ? req.body.id : "";
  if (!id) { res.status(400).json({ error: "Message id is required" }); return; }
  const index = pendingMessages.findIndex((message) => message.id === id);
  if (index >= 0) pendingMessages.splice(index, 1);
  res.json({ acknowledged: index >= 0 });
});

app.all("/mcp", authenticate, async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  const transport = new StreamableHTTPServerTransport({ sessionIdGenerator: undefined, enableJsonResponse: true });
  const server = createMcpServer();
  try {
    res.on("close", () => { void transport.close(); void server.close(); });
    await server.connect(transport);
    await transport.handleRequest(req, res, req.body);
  } catch (error) {
    if (!res.headersSent) res.status(500).json({ error: error instanceof Error ? error.message : "MCP request failed" });
  }
});

app.listen(PORT, "0.0.0.0", () => {
  console.log(`AI COUNCIL MCP connector listening on port ${PORT}`);
});
