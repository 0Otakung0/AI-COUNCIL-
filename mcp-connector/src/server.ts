import express, { type Request, type Response, type NextFunction } from "express";
import { randomBytes, timingSafeEqual } from "node:crypto";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { z } from "zod";

const PORT = Number(process.env.PORT ?? 8787);
const MCP_TOKEN = process.env.MCP_ACCESS_TOKEN ?? "";
const COUNCIL_API_URL = (process.env.COUNCIL_API_URL ?? "").replace(/\/$/, "");
const COUNCIL_API_TOKEN = process.env.COUNCIL_API_TOKEN ?? "";

if (!MCP_TOKEN) throw new Error("MCP_ACCESS_TOKEN is required.");
if (!COUNCIL_API_URL) throw new Error("COUNCIL_API_URL is required.");

const app = express();
app.use(express.json({ limit: "256kb" }));

function safeEqual(a: string, b: string): boolean {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  return left.length === right.length && timingSafeEqual(left, right);
}

function authenticate(req: Request, res: Response, next: NextFunction) {
  const header = req.header("authorization") ?? "";
  const supplied = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (!supplied || !safeEqual(supplied, MCP_TOKEN)) {
    res.status(401).json({ error: "Unauthorized" });
    return;
  }
  next();
}

async function council(path: string, init: RequestInit = {}) {
  const headers = new Headers(init.headers);
  headers.set("accept", "application/json");
  if (init.body) headers.set("content-type", "application/json");
  if (COUNCIL_API_TOKEN) headers.set("authorization", `Bearer ${COUNCIL_API_TOKEN}`);
  const response = await fetch(`${COUNCIL_API_URL}${path}`, { ...init, headers, signal: AbortSignal.timeout(20_000) });
  const body = await response.text();
  if (!response.ok) throw new Error(`AI COUNCIL API ${response.status}: ${body.slice(0, 500)}`);
  try { return body ? JSON.parse(body) : {}; }
  catch { throw new Error("AI COUNCIL API returned invalid JSON."); }
}

function createMcpServer() {
  const server = new McpServer({ name: "ai-council-connector", version: "0.1.0" });

  server.tool("get_council_status", "Check whether the AI COUNCIL service is reachable and ready.", {}, async () => {
    const result = await council("/api/status");
    return { content: [{ type: "text", text: JSON.stringify(result) }] };
  });

  server.tool("list_council_members", "List the AI agents configured in AI COUNCIL.", {}, async () => {
    const result = await council("/api/members");
    return { content: [{ type: "text", text: JSON.stringify(result) }] };
  });

  server.tool("ask_council", "Submit a topic for the AI COUNCIL to discuss. Returns a meeting ID; use get_meeting_result to retrieve the outcome.", {
    topic: z.string().min(1).max(8000).describe("Question or topic for the council"),
  }, async ({ topic }) => {
    const result = await council("/api/meetings", {
      method: "POST",
      body: JSON.stringify({ topic, source: "mcp" }),
    });
    return { content: [{ type: "text", text: JSON.stringify(result) }] };
  });

  server.tool("get_meeting_result", "Retrieve the status and transcript/result for a previously submitted meeting.", {
    meeting_id: z.string().min(1).max(128).describe("Meeting ID returned by ask_council"),
  }, async ({ meeting_id }) => {
    const result = await council(`/api/meetings/${encodeURIComponent(meeting_id)}`);
    return { content: [{ type: "text", text: JSON.stringify(result) }] };
  });

  return server;
}

app.get("/health", (_req, res) => res.json({ ok: true, service: "ai-council-mcp-connector" }));

app.all("/mcp", authenticate, async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  const transport = new StreamableHTTPServerTransport({
    sessionIdGenerator: undefined,
    enableJsonResponse: true,
  });
  try {
    const server = createMcpServer();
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
