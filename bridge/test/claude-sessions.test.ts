import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { afterEach, describe, expect, it } from "vitest";
import { listClaudeSessions, readClaudeSession } from "../src/claude-sessions.js";

const ID = "251b9870-6af1-4039-a248-fdeeb9dffcd3";

let root = "";

function projectWith(lines: unknown[]): string {
  root = mkdtempSync(join(tmpdir(), "claudroid-claude-sessions-"));
  const project = join(root, "-home-yousa-project-demo");
  mkdirSync(project, { recursive: true });
  writeFileSync(join(project, `${ID}.jsonl`), lines.map((line) => JSON.stringify(line)).join("\n"));
  return root;
}

afterEach(() => {
  if (root) rmSync(root, { recursive: true, force: true });
  root = "";
});

const transcript = [
  {
    type: "user",
    cwd: "/home/yousa/project/demo",
    timestamp: "2026-12-08T07:00:00.000Z",
    message: { role: "user", content: [{ type: "text", text: "帮我看看这个 bug" }] },
  },
  {
    type: "assistant",
    timestamp: "2026-12-08T07:00:01.000Z",
    message: {
      role: "assistant",
      model: "claude-sonnet-5-5",
      content: [
        { type: "thinking", thinking: "先读文件" },
        { type: "text", text: "我来检查。" },
        { type: "tool_use", id: "tool-1", name: "Read", input: { file_path: "/tmp/a" } },
      ],
    },
  },
  {
    type: "user",
    timestamp: "2026-12-08T07:00:02.000Z",
    message: {
      role: "user",
      content: [{ type: "tool_result", tool_use_id: "tool-1", content: "file body" }],
    },
  },
  {
    type: "assistant",
    timestamp: "2026-12-08T07:00:03.000Z",
    message: { role: "assistant", content: [{ type: "text", text: "修好了。" }] },
  },
  { type: "summary", summary: "ignored metadata" },
];

describe("claude session projection", () => {
  it("lists the host transcripts with title, cwd and model", async () => {
    projectWith(transcript);
    const sessions = await listClaudeSessions(root);
    expect(sessions).toHaveLength(1);
    expect(sessions[0]).toMatchObject({
      id: ID,
      cwd: "/home/yousa/project/demo",
      title: "帮我看看这个 bug",
      model: "claude-sonnet-5-5",
    });
    expect(sessions[0]!.size).toBeGreaterThan(0);
    expect(sessions[0]!.updatedAt).toBeGreaterThan(0);
  });

  it("maps thinking, text and paired tool results into renderable messages", async () => {
    projectWith(transcript);
    const detail = await readClaudeSession(ID, root);
    expect(detail.title).toBe("帮我看看这个 bug");
    expect(detail.messages.map((m) => m.role)).toEqual(["user", "assistant", "assistant"]);
    const assistant = detail.messages[1]!;
    expect(assistant.blocks.map((b) => b.kind)).toEqual(["thinking", "text", "tool"]);
    expect(assistant.blocks[2]).toMatchObject({
      kind: "tool",
      name: "Read",
      output: "file body",
      isError: false,
    });
    expect(detail.messages[2]!.blocks[0]).toMatchObject({ kind: "text", text: "修好了。" });
  });

  it("rejects malformed and unknown ids without touching other files", async () => {
    projectWith(transcript);
    await expect(readClaudeSession("../../etc/passwd", root)).rejects.toMatchObject({ status: 400 });
    await expect(readClaudeSession("00000000-0000-0000-0000-000000000000", root)).rejects.toMatchObject({
      status: 404,
    });
  });
});
