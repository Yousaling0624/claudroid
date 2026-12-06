import { spawn } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { createServer, type Server } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { afterEach, describe, expect, it } from "vitest";

const bridgeRoot = fileURLToPath(new URL("..", import.meta.url));
const tempDirs: string[] = [];
const servers: Server[] = [];

function tempDir(): string {
  const dir = mkdtempSync(join(tmpdir(), "claudroid-bridge-cli-"));
  tempDirs.push(dir);
  return dir;
}

async function occupyPort(): Promise<number> {
  const server = createServer();
  servers.push(server);
  await new Promise<void>((resolve, reject) => {
    server.once("error", reject);
    server.listen(0, "127.0.0.1", () => resolve());
  });
  const address = server.address();
  if (address === null || typeof address === "string") throw new Error("无法获取测试端口");
  return address.port;
}

function runStart(configFile: string): Promise<{ code: number | null; stderr: string }> {
  return new Promise((resolve, reject) => {
    const child = spawn(
      process.execPath,
      ["--import", "tsx", join(bridgeRoot, "src/cli.ts"), "start", "--config", configFile],
      { cwd: bridgeRoot, env: process.env },
    );
    let stderr = "";
    child.stderr.on("data", (chunk: Buffer) => {
      stderr += chunk.toString("utf8");
    });
    child.on("error", reject);
    child.on("close", (code) => resolve({ code, stderr }));
  });
}

afterEach(async () => {
  for (const dir of tempDirs.splice(0)) rmSync(dir, { recursive: true, force: true });
  for (const server of servers.splice(0)) {
    await new Promise<void>((resolve) => server.close(() => resolve()));
  }
});

describe("claudroid-bridge start", () => {
  it("does not overwrite admin-token when the port is already in use", async () => {
    const port = await occupyPort();
    const dir = tempDir();
    const configFile = join(dir, "config.json");
    writeFileSync(
      configFile,
      JSON.stringify({
        bind: "127.0.0.1",
        port,
        roots: [dir],
        defaultCwd: dir,
        tunnel: { mode: "off" },
      }),
    );
    const tokenFile = join(dir, "admin-token");
    writeFileSync(tokenFile, "running-daemon-token\n");

    const result = await runStart(configFile);

    expect(result.code).toBe(1);
    expect(result.stderr).toContain(`端口 ${port} 已被占用`);
    expect(readFileSync(tokenFile, "utf8")).toBe("running-daemon-token\n");
  }, 30_000);
});
