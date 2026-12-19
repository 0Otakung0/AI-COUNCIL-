# AI COUNCIL — Project status

## Target
Functional Android APK MVP. Prioritize a usable two-agent discussion flow and safe, user-approved MCP tool calls before optional features.

## Implemented
- Native Kotlin Android UI (programmatic Views; no Compose).
- Two configurable agents and a shared one-round discussion flow.
- Demo mode with scripted responses (not a real language model).
- Optional OpenAI-compatible Chat Completions endpoint using HttpURLConnection.
- Settings persisted with SharedPreferences.
- MCP Streamable HTTP connection, initialization, protocol/session headers, tool discovery, and tool calls.
- MCP tool catalog and manual JSON arguments dialog.
- User approval is required before every tool call.
- Tool results are retained for the next Council round and inserted into its prompt.
- Local AI Tool Planner can propose a discovered tool; the user must approve before execution.
- Basic required-field and JSON value-type validation for manual and AI-proposed tool arguments.

## Verified
- GitHub Actions Android debug APK build passed on commit `b9016d411341fc2c18073ce23964e9a39eae2990` (workflow run #19).
- User successfully connected the public MCP test fixture at `https://mcptest.io/fixtures/echo/mcp`, discovered tools, and called `add` with arguments `a=2,b=3`; server returned structured result `sum=5`.
- The manual MCP call path is therefore verified against that test server.

## In progress / not yet verified
- Workflow run #20 for commit `c1ac63d3ec009cd2ddcae0f5771aa310f125ce50` is building the debug APK with argument validation. Do not treat it as passed until GitHub reports a successful conclusion and uploaded artifact.
- AI Tool Planner has not yet been verified end-to-end against a real OpenAI-compatible model endpoint.
- Physical Android installation, layout, network, and lifecycle testing remain outstanding.
- The user must start the next Council round manually after a tool call to pass the result into the agents.
- One MCP server is supported at a time.
- Planner JSON extraction is still simple and should be hardened before broader use.

## Build configuration
- Android Gradle build via `.github/workflows/android-apk.yml`.
- Debug artifact name: `ai-council-debug-apk`.
- Debug APK is for testing; it is not a signed production release.

## Next steps
1. Confirm workflow #20 completes and publishes its artifact.
2. Test missing required arguments and incorrect JSON types in the app.
3. Configure a compatible local model endpoint and test the planner -> approval -> tool call -> next Council round sequence.
4. Install and test on a physical Android device; fix any issues found.
5. Only then call the MVP ready for broader use.
