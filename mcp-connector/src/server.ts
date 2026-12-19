import express, { type Request, type Response, type NextFunction } from "express";
import { randomBytes, randomUUID, timingSafeEqual } from "node:crypto";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { z } from "zod";

const PORT = Number(process.env.PORT ?? 8787);
const MCP_TOKEN = process.env.MCP_ACCESS_TOKEN ?? "";
const COUNCIL_API_URL = (process.env.COUNCIL_API_URL ?? "").replace(/\/$/, "");
const COUNCIL_API_TOKEN = process.env.COUNCIL_API_TOKEN ?? "";
const COUNCIL_DEVICE_TOKEN = process.env.COUNCIL_DEVICE_TOKEN ?? "";
const pendingMessages: Array<{ id: string; text: string; created_at: string }> = [];

if (!MCP_TOKEN) throw new Error("MCP_ACCESS_TOKEN is required.");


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


