import { describe, expect, it } from "vitest";
import type { RunCallbacks, RunRequest } from "../src/runner.js";
import {
  buildQueryOptions,
  TURN_SETTINGS,
  withQuestionAnswers,
} from "../src/sdk-runner.js";

function makeRequest(overrides: Partial<RunRequest> = {}): RunRequest {
  return {
    cwd: "/tmp/work",
    prompt: "hello",
    permissionMode: "default",
    signal: new AbortController().signal,
    ...overrides,
  };
}

const noopCallbacks: RunCallbacks = {
  onMessage: () => {},
  onPermission: async () => ({ behavior: "deny", message: "no" }),
};

describe("buildQueryOptions", () => {
  it("disables WebFetch's domain preflight for daemon turns", () => {
    // The daemon rarely inherits an interactive shell's proxy; without this the
    // host's own `claude` fetches fine while every remote WebFetch fails before
    // the target page is requested.
    const options = buildQueryOptions(makeRequest(), noopCallbacks, new AbortController());
    expect(options.settings).toEqual(TURN_SETTINGS);
    expect(TURN_SETTINGS.skipWebFetchPreflight).toBe(true);
  });

  it("forwards cwd, resume, model and permission mode", () => {
    const options = buildQueryOptions(
      makeRequest({
        cwd: "/srv/project",
        resumeSessionId: "session-9",
        model: "claude-sonnet-5-5",
        permissionMode: "auto",
      }),
      noopCallbacks,
      new AbortController(),
    );
    expect(options.cwd).toBe("/srv/project");
    expect(options.resume).toBe("session-9");
    expect(options.model).toBe("claude-sonnet-5-5");
    expect(options.permissionMode).toBe("auto");
    expect(options.includePartialMessages).toBe(true);
  });

  it("only allows bypass when the host already opted in", () => {
    const request = makeRequest({ permissionMode: "bypassPermissions" });
    const options = buildQueryOptions(request, noopCallbacks, new AbortController());
    expect(options.allowDangerouslySkipPermissions).toBe(true);
    const safe = buildQueryOptions(makeRequest(), noopCallbacks, new AbortController());
    expect(safe.allowDangerouslySkipPermissions).toBeUndefined();
  });
});

const questionInput = {
  questions: [
    {
      question: "Which library?",
      header: "Library",
      options: [
        { label: "A", description: "first" },
        { label: "B", description: "second" },
      ],
      multiSelect: false,
    },
  ],
};

function questionOptions(
  decision: Awaited<ReturnType<RunCallbacks["onPermission"]>>,
) {
  const callbacks: RunCallbacks = {
    onMessage: () => {},
    onPermission: async () => decision,
  };
  return buildQueryOptions(makeRequest(), callbacks, new AbortController());
}

describe("AskUserQuestion", () => {
  it("merges answers into updatedInput and never grants permissions", async () => {
    const options = questionOptions({
      behavior: "allow",
      answers: { "Which library?": "A" },
      always: true,
    });
    const result = await options.canUseTool!("AskUserQuestion", questionInput, {
      signal: new AbortController().signal,
      toolUseID: "tool-1",
      requestId: "req-1",
      suggestions: [{ type: "addRules", rules: [], behavior: "allow", destination: "session" }],
    });
    expect(result).toMatchObject({
      behavior: "allow",
      updatedInput: { ...questionInput, answers: { "Which library?": "A" } },
    });
    if (result.behavior === "allow") {
      expect(result.updatedPermissions).toBeUndefined();
    }
  });

  it("fails closed when an allow carries no usable answers", async () => {
    const options = questionOptions({ behavior: "allow" });
    const result = await options.canUseTool!("AskUserQuestion", questionInput, {
      signal: new AbortController().signal,
      toolUseID: "tool-1",
      requestId: "req-1",
    });
    expect(result).toMatchObject({ behavior: "deny" });
    if (result.behavior === "deny") expect(result.message).toMatch(/没有回答/);
  });

  it("does not let answers mutate another tool's input", async () => {
    const options = questionOptions({
      behavior: "allow",
      answers: { "Which library?": "A" },
    });
    const input = { command: "ls" };
    const result = await options.canUseTool!("Bash", input, {
      signal: new AbortController().signal,
      toolUseID: "tool-1",
      requestId: "req-1",
    });
    expect(result).toMatchObject({ behavior: "allow", updatedInput: input });
  });

  it("filters blank answers in the pure helper", () => {
    expect(withQuestionAnswers({}, undefined)).toBeUndefined();
    expect(withQuestionAnswers({}, {})).toBeUndefined();
    expect(withQuestionAnswers({}, { " ": "x", q: " " })).toBeUndefined();
    expect(withQuestionAnswers({ questions: [] }, { q: "A" })).toEqual({
      questions: [],
      answers: { q: "A" },
    });
  });
});
