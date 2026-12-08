import { createReadStream } from "node:fs";
import { readdir, realpath, stat } from "node:fs/promises";
import { homedir } from "node:os";
import path from "node:path";
import { createInterface } from "node:readline";
import { HttpError } from "./errors.js";

/**
 * Read-only view of the CLI transcripts under `~/.claude/projects`.
 *
 * The daemon never rewrites these files: Claude Code owns them. We only project
 * them into a small, bounded wire shape the app can render or import. Every path
 * is derived from a validated session id inside the fixed root, so a malicious
 * client cannot ask for arbitrary files (docs/REMOTE_HOST.md).
 */

const SESSION_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const MAX_LIST = 200;
const MAX_LINES = 4000;
const MAX_MESSAGES = 500;
const MAX_BLOCK_CHARS = 20_000;
const MAX_TITLE = 80;

export interface ClaudeBlock {
  kind: "text" | "thinking" | "tool";
  text?: string;
  id?: string;
  name?: string;
  input?: string;
  output?: string;
  isError?: boolean;
}

export interface ClaudeMessage {
  role: "user" | "assistant";
  ts: number;
  blocks: ClaudeBlock[];
}

export interface ClaudeSessionSummary {
  id: string;
  cwd: string;
  title: string;
  updatedAt: number;
  size: number;
  model?: string;
}

export interface ClaudeSessionDetail extends ClaudeSessionSummary {
  messages: ClaudeMessage[];
}

export function claudeProjectsRoot(): string {
  return path.join(homedir(), ".claude", "projects");
}

function clip(text: string, limit = MAX_BLOCK_CHARS): string {
  return text.length > limit ? `${text.slice(0, limit)}…（已截断）` : text;
}

function textOf(content: unknown): string {
  if (typeof content === "string") return content;
  if (!Array.isArray(content)) return "";
  return content
    .map((part) => {
      if (!part || typeof part !== "object") return "";
      const block = part as Record<string, unknown>;
      if (block.type === "text" && typeof block.text === "string") return block.text;
      return "";
    })
    .filter(Boolean)
    .join("\n");
}

/**
 * The agent harness occasionally persists its own continuation summary as a user
 * turn. It is not something the user typed, and at 20k characters it would bury
 * the real conversation, so it is neither a title nor a rendered message.
 */
const CONTINUATION = /^This session is being continued from a previous conversation/i;

/** Removes harness-injected context so a title is the user's own words. */
function cleanUserText(text: string): string {
  return text
    .replace(/<system-reminder>[\s\S]*?<\/system-reminder>/gi, " ")
    .replace(
      /<(?:local-command-[a-z-]*|command-name|command-message|command-args|command-stdout)>[\s\S]*?<\/(?:local-command-[a-z-]*|command-name|command-message|command-args|command-stdout)>/gi,
      " ",
    )
    .replace(/\s+/g, " ")
    .trim();
}

/** First visible prompt, used as the drawer title. */
function firstUserText(line: Record<string, unknown>): string {
  if (line.isMeta === true) return "";
  const message = line.message as Record<string, unknown> | undefined;
  const text = cleanUserText(textOf(message?.content));
  return CONTINUATION.test(text) ? "" : text;
}

function titleOf(text: string, id: string): string {
  const clean = text.trim();
  if (!clean) return `Claude 会话 ${id.slice(0, 8)}`;
  return clean.length > MAX_TITLE ? `${clean.slice(0, MAX_TITLE)}…` : clean;
}

interface Candidate {
  id: string;
  file: string;
  updatedAt: number;
  size: number;
}

async function candidates(root: string): Promise<Candidate[]> {
  const out: Candidate[] = [];
  let projects;
  try {
    projects = await readdir(root, { withFileTypes: true });
  } catch {
    return out;
  }
  for (const project of projects) {
    if (!project.isDirectory()) continue;
    let files;
    try {
      files = await readdir(path.join(root, project.name), { withFileTypes: true });
    } catch {
      continue;
    }
    for (const file of files) {
      if (!file.isFile() || !file.name.endsWith(".jsonl")) continue;
      const id = file.name.slice(0, -".jsonl".length);
      if (!SESSION_ID.test(id)) continue;
      const full = path.join(root, project.name, file.name);
      try {
        const info = await stat(full);
        out.push({ id, file: full, updatedAt: info.mtimeMs, size: info.size });
      } catch {
        // A transcript can disappear between readdir and stat; skip it.
      }
    }
  }
  out.sort((a, b) => b.updatedAt - a.updatedAt);
  return out;
}

/** Scans only the head of a transcript: cwd, first prompt and model. */
async function peek(file: string): Promise<{ cwd: string; title: string; model?: string }> {
  let cwd = "";
  let title = "";
  let model: string | undefined;
  const reader = createInterface({
    input: createReadStream(file, { encoding: "utf8", start: 0 }),
    crlfDelay: Infinity,
  });
  let lines = 0;
  try {
    for await (const line of reader) {
      if (++lines > 40) break;
      if (!line.trim()) continue;
      let entry: Record<string, unknown>;
      try {
        entry = JSON.parse(line) as Record<string, unknown>;
      } catch {
        continue;
      }
      if (!cwd && typeof entry.cwd === "string") cwd = entry.cwd;
      const message = entry.message as Record<string, unknown> | undefined;
      if (!model && typeof message?.model === "string") model = message.model;
      if (!title && entry.type === "user") title = firstUserText(entry);
      if (title && cwd && model) break;
    }
  } finally {
    reader.close();
  }
  return { cwd, title, model };
}

export async function listClaudeSessions(root = claudeProjectsRoot()): Promise<ClaudeSessionSummary[]> {
  const found = (await candidates(root)).slice(0, MAX_LIST);
  const out: ClaudeSessionSummary[] = [];
  for (const item of found) {
    const head = await peek(item.file);
    out.push({
      id: item.id,
      cwd: head.cwd,
      title: titleOf(head.title, item.id),
      updatedAt: Math.round(item.updatedAt),
      size: item.size,
      ...(head.model ? { model: head.model } : {}),
    });
  }
  return out;
}

async function findSessionFile(id: string, root: string): Promise<string> {
  const projects = await readdir(root, { withFileTypes: true }).catch(() => []);
  for (const project of projects) {
    if (!project.isDirectory()) continue;
    const file = path.join(root, project.name, `${id}.jsonl`);
    try {
      if ((await stat(file)).isFile()) return file;
    } catch {
      // Try the next project.
    }
  }
  throw new HttpError("找不到这个 Claude 会话。", 404);
}

export async function readClaudeSession(id: string, root = claudeProjectsRoot()): Promise<ClaudeSessionDetail> {
  if (!SESSION_ID.test(id)) throw new HttpError("会话 id 格式无效。", 400);
  const file = await findSessionFile(id, root);
  // Defence in depth: the id carries no slashes, but a symlinked project dir could
  // still escape the transcript root.
  const [real, realRoot] = await Promise.all([realpath(file), realpath(root).catch(() => root)]);
  if (!real.startsWith(`${realRoot}${path.sep}`)) throw new HttpError("找不到这个 Claude 会话。", 404);

  const info = await stat(real);
  const messages: ClaudeMessage[] = [];
  const tools = new Map<string, ClaudeBlock>();
  // The CLI persists every API response as its own `assistant` line, and one
  // response may itself be split into several lines (thinking, text, tool_use).
  // The app shows one Claude bubble per user turn, so consecutive assistant
  // records are accumulated until the next user prompt; tool results in between
  // belong to the same turn and must not split it.
  let currentAssistant: ClaudeMessage | null = null;
  let cwd = "";
  let title = "";
  let model: string | undefined;

  const reader = createInterface({
    input: createReadStream(real, { encoding: "utf8" }),
    crlfDelay: Infinity,
  });
  let lines = 0;
  try {
    for await (const line of reader) {
      if (++lines > MAX_LINES) break;
      if (!line.trim()) continue;
      let entry: Record<string, unknown>;
      try {
        entry = JSON.parse(line) as Record<string, unknown>;
      } catch {
        continue;
      }
      if (!cwd && typeof entry.cwd === "string") cwd = entry.cwd;
      const message = entry.message as Record<string, unknown> | undefined;
      if (message && typeof message.model === "string" && !model) model = message.model;
      const ts = Date.parse(String(entry.timestamp ?? "")) || Math.round(info.mtimeMs);

      if (entry.type === "assistant" && message) {
        const blocks: ClaudeBlock[] = [];
        const content = message.content;
        if (Array.isArray(content)) {
          for (const raw of content) {
            if (!raw || typeof raw !== "object") continue;
            const block = raw as Record<string, unknown>;
            if (block.type === "text" && typeof block.text === "string" && block.text.trim()) {
              blocks.push({ kind: "text", text: clip(block.text) });
            } else if (block.type === "thinking" && typeof block.thinking === "string" && block.thinking.trim()) {
              blocks.push({ kind: "thinking", text: clip(block.thinking) });
            } else if (block.type === "tool_use") {
              const tool: ClaudeBlock = {
                kind: "tool",
                id: typeof block.id === "string" ? block.id : `tool-${lines}`,
                name: typeof block.name === "string" ? block.name : "tool",
                input: clip(JSON.stringify(block.input ?? {})),
              };
              tools.set(tool.id!, tool);
              blocks.push(tool);
            }
          }
        }
        if (blocks.length > 0) {
          if (currentAssistant) {
            currentAssistant.blocks.push(...blocks);
          } else {
            currentAssistant = { role: "assistant", ts, blocks };
            messages.push(currentAssistant);
          }
        }
      } else if (entry.type === "user" && !entry.isMeta) {
        const content = message?.content;
        const blocks: ClaudeBlock[] = [];
        if (typeof content === "string") {
          const text = cleanUserText(content);
          if (text && !CONTINUATION.test(text)) blocks.push({ kind: "text", text: clip(text) });
        } else if (Array.isArray(content)) {
          for (const raw of content) {
            if (!raw || typeof raw !== "object") continue;
            const block = raw as Record<string, unknown>;
            if (block.type === "text" && typeof block.text === "string" && block.text.trim()) {
              blocks.push({ kind: "text", text: clip(block.text) });
            } else if (block.type === "tool_result" && typeof block.tool_use_id === "string") {
              const tool = tools.get(block.tool_use_id);
              if (tool) {
                tool.output = clip(textOf(block.content) || String(block.content ?? ""));
                tool.isError = block.is_error === true;
              }
            }
          }
        }
        // A string entry is always a prompt boundary (a real prompt, a slash
        // command or a continuation summary). Array entries are only boundaries
        // when they carry visible prompt text; tool results must keep the turn
        // open so the whole reply folds into one bubble.
        if (typeof content === "string" || blocks.length > 0) currentAssistant = null;
        if (blocks.length > 0) {
          if (!title) title = firstUserText(entry);
          messages.push({ role: "user", ts, blocks });
        }
      }
    }
  } finally {
    reader.close();
  }

  // A very long session must not produce an unbounded response.
  const bounded = messages.length > MAX_MESSAGES ? messages.slice(-MAX_MESSAGES) : messages;

  return {
    id,
    cwd,
    title: titleOf(title, id),
    updatedAt: Math.round(info.mtimeMs),
    size: info.size,
    ...(model ? { model } : {}),
    messages: bounded,
  };
}
