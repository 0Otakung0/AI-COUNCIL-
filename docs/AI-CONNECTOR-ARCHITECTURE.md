# AI COUNCIL — AI Connector Architecture

## Product metaphor

AI COUNCIL is the central meeting room. External AI systems are departments/members. Plugins are the corridors and gateways through which members and external capabilities reach the meeting room.

## Core concepts

- **Council Room:** owns the meeting, transcript, agenda, turn order, member responses, moderation, and final synthesis.
- **AI Member:** a configured participant with a stable member ID, display name, provider, model, role/instructions, enabled state, and connection status.
- **AI Connector:** an adapter that sends a request to one provider or compatible endpoint and normalizes its response into a common Council message.
- **Plugin Corridor:** plugin integrations that expose tools/capabilities to the Council or provide a bridge to an external system. MCP is primarily a tool protocol; an MCP server does not automatically make an AI a participant. An AI member needs an explicit connector/bridge.
- **Council Orchestrator:** selects enabled members, dispatches the agenda, collects responses, manages discussion rounds, and asks for synthesis.

## Target flow

1. User creates a meeting and writes an agenda.
2. Orchestrator selects enabled AI Members.
3. Each member's connector sends the agenda to its configured provider.
4. Responses are normalized and displayed in the same meeting transcript with member identity.
5. In a discussion round, each member may receive the agenda plus earlier member responses, subject to configured context limits.
6. Moderator/synthesis step produces a summary, disagreements, and open questions.
7. Plugin tools are offered to members only through explicit tool routing and user approval for side-effectful actions.

## Connector contract

The first implementation is now present in `app/src/main/java/com/aicouncil/app/AIProviderAdapter.kt`:
- `AIProviderAdapter.buildRequest(...)` converts the normalized Council prompt into a provider request.
- `AIProviderAdapter.extractText(...)` converts a provider response into Council text.
- `OpenAICompatibleAdapter` preserves the existing Chat Completions wire format.
- `AnthropicAdapter` targets `POST https://api.anthropic.com/v1/messages`, uses the `x-api-key` and `anthropic-version` headers, and normalizes text blocks from the Messages response.
- `GeminiAdapter` targets `models/{model}:generateContent`, uses the `x-goog-api-key` header, and normalizes candidate text parts.
- The settings screen allows each of the two current member seats to select a provider and test its connection. When both seats use the same provider, member 2 can inherit member 1's endpoint/model/key; different providers require their own model and credentials.

Provider protocol references: [Anthropic Messages API](https://platform.claude.com/docs/en/api/messages/create) and [Gemini generateContent API](https://ai.google.dev/api/generate-content).

Future adapters should add provider-specific configuration validation, connection testing, optional model discovery, normalized response metadata, and safe error reporting. The current interface is intentionally small; it does not yet expose usage metadata or model discovery.

Initial connector candidates:
- OpenAI API-compatible connector
- Anthropic Messages API connector
- Google Gemini API connector
- Generic OpenAI-compatible endpoint connector

Do not claim that consumer ChatGPT, Claude, Gemini, or Grok app sessions can be called directly through their logged-in sessions. Consumer app sessions are not interchangeable with provider APIs. Direct participation requires an officially supported API, an authorized connector, or a user-operated bridge exposing a documented interface.

## Cost and credentials

- Prefer providers/endpoints with a genuine free tier or user-operated local/self-hosted option.
- Never promise that all providers are free. Provider API access may require an account, API key, quota, or billing.
- Never ask users to paste secrets into source code or commit credentials.
- Store user-supplied credentials securely on-device where feasible; redact them from logs and exports.
- A provider connector must clearly show whether it is free, quota-limited, or potentially billable before use.

## Plugin boundary

MCP remains supported for tools and external capabilities. It should not be conflated with AI model connectivity:
- MCP tools/list and tools/call expose tools.
- AI Connectors expose model inference / member responses.
- A plugin may optionally implement a bridge that turns an external AI service into a Council member, but this must be explicit and documented.

## Migration from current MVP

Current MVP has two configurable agents sharing one OpenAI-compatible endpoint and a single MCP server connection. The existing endpoint client can become the first generic connector adapter. The current Local AI Tool Planner should be treated as optional tool-routing logic, not the architecture's primary AI connection model.

Recommended implementation order:
1. Introduce AI Member and Connector configuration models while preserving the current two-agent flow.
2. Add automated request/response fixture tests for all three adapters before considering provider support fully verified.
3. Add provider-specific connectors only when their request/response formats are implemented and tested.
4. Change meeting orchestration to dispatch to multiple configured members and normalize responses.
5. Add connector testing, credential handling, per-provider status, and clear cost disclosures.
6. Keep MCP tools in the Plugin Corridor and route them through explicit approval.

## Non-goals / safety boundaries

- No scraping or reverse-engineering private consumer-app sessions.
- No pretending a ChatGPT app login is an OpenAI API key.
- No bypassing provider authentication, quotas, or terms.
- No silent or unapproved side-effectful plugin calls.