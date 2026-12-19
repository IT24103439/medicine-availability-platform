// Starts the whole application locally, runs the browser tests, then stops everything it started.
// Needs Docker (for PostgreSQL) and JAVA_HOME pointing at a Java 21 installation.
import { spawn, spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { startFakeIdentityProvider } from '../support/fakeIdentityProvider.mjs';

const e2eDir = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const apiDir = join(e2eDir, '..', 'api');
const webDir = join(e2eDir, '..', 'web');

// Ports and names differ from the development defaults so a normal local run is not disturbed.
const PORTS = { database: 55432, api: 18080, web: 14173, identity: 19099 };
const CONTAINER = 'medicine-e2e-db';
const CLIENT_ID = 'e2e-web-client';
const ADMIN_SUBJECT = 'e2e-admin';
const APP_ORIGIN = `http://localhost:${PORTS.web}`;
const API_ORIGIN = `http://localhost:${PORTS.api}`;

const children = [];
let identity = null;

function fail(message) {
  throw new Error(message);
}

function run(command, args, options = {}) {
  return spawnSync(command, args, { encoding: 'utf8', ...options });
}

function start(name, command, args, options) {
  const child = spawn(command, args, { stdio: ['ignore', 'inherit', 'inherit'], ...options });
  child.on('error', (error) => console.error(`${name} failed to start: ${error.message}`));
  children.push(child);
  return child;
}

async function waitFor(description, check, timeoutMs = 120_000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    if (await check().catch(() => false)) return;
    await new Promise((done) => setTimeout(done, 1000));
  }
  fail(`Timed out waiting for ${description}.`);
}

function javaExecutable() {
  const home = process.env.JAVA_HOME;
  if (!home) fail('Set JAVA_HOME to a Java 21 installation.');
  return join(home, 'bin', process.platform === 'win32' ? 'java.exe' : 'java');
}

async function startDatabase() {
  run('docker', ['rm', '-f', CONTAINER]);
  const result = run('docker', [
    'run', '--rm', '-d', '--name', CONTAINER,
    '-e', 'POSTGRES_PASSWORD=e2e', '-e', 'POSTGRES_DB=medicine_e2e',
    '-p', `127.0.0.1:${PORTS.database}:5432`,
    'postgres:18-alpine',
  ]);
  if (result.status !== 0) fail(`Docker could not start PostgreSQL: ${result.stderr}`);
  // The image restarts once while initialising, so ask over TCP rather than the socket.
  await waitFor('PostgreSQL', async () =>
    run('docker', ['exec', CONTAINER, 'psql', '-h', '127.0.0.1', '-U', 'postgres', '-d', 'medicine_e2e', '-c', 'select 1']).status === 0,
  );
}

async function startApi() {
  // The shell splits unquoted paths, and this repository may live in a folder with spaces.
  const build = run(`"${join(apiDir, process.platform === 'win32' ? 'mvnw.cmd' : 'mvnw')}"`, ['-q', '-B', '-DskipTests', 'package'], {
    cwd: apiDir,
    shell: process.platform === 'win32',
    stdio: 'inherit',
  });
  if (build.status !== 0) fail('The API could not be built.');
  const jar = join(apiDir, 'target', 'medicine-availability-api-0.1.0-SNAPSHOT.jar');
  if (!existsSync(jar)) fail(`Missing ${jar}.`);
  start('api', javaExecutable(), ['-jar', jar], {
    env: {
      ...process.env,
      PORT: String(PORTS.api),
      SPRING_DATASOURCE_URL: `jdbc:postgresql://localhost:${PORTS.database}/medicine_e2e`,
      SPRING_DATASOURCE_USERNAME: 'postgres',
      SPRING_DATASOURCE_PASSWORD: 'e2e',
      APP_CORS_ALLOWED_ORIGIN: APP_ORIGIN,
      APP_SECURITY_ISSUER: identity.issuer,
      APP_SECURITY_AUDIENCE: CLIENT_ID,
      APP_SECURITY_JWKS_URI: `http://127.0.0.1:${PORTS.identity}/jwks`,
      APP_FIRST_ADMINISTRATOR_SUBJECT: ADMIN_SUBJECT,
    },
  });
  await waitFor('the API', async () => (await fetch(`${API_ORIGIN}/actuator/health`)).ok, 180_000);
}

async function startWeb() {
  const vite = join(webDir, 'node_modules', 'vite', 'bin', 'vite.js');
  if (!existsSync(vite)) fail('Run npm ci in apps/web first.');
  const outDir = join(e2eDir, '.build', 'web');
  const env = {
    ...process.env,
    VITE_API_BASE_URL: API_ORIGIN,
    VITE_OIDC_AUTHORITY: identity.issuer,
    VITE_OIDC_CLIENT_ID: CLIENT_ID,
  };
  const build = run(process.execPath, [vite, 'build', '--outDir', outDir, '--emptyOutDir'], { cwd: webDir, env, stdio: 'inherit' });
  if (build.status !== 0) fail('The frontend could not be built.');
  start('web', process.execPath, [vite, 'preview', '--outDir', outDir, '--port', String(PORTS.web), '--strictPort'], { cwd: webDir, env });
  await waitFor('the frontend', async () => (await fetch(APP_ORIGIN)).ok);
}

async function stopEverything() {
  for (const child of children) child.kill();
  await identity?.close();
  run('docker', ['stop', CONTAINER]);
}

async function main() {
  identity = startFakeIdentityProvider({ port: PORTS.identity, clientId: CLIENT_ID, appOrigin: APP_ORIGIN });
  await startDatabase();
  await startApi();
  await startWeb();
  const cli = join(e2eDir, 'node_modules', '@playwright', 'test', 'cli.js');
  // Not spawnSync: the identity provider runs in this process and must keep answering while the tests run.
  const tests = spawn(process.execPath, [cli, 'test', ...process.argv.slice(2)], {
    cwd: e2eDir,
    stdio: 'inherit',
    env: { ...process.env, E2E_APP_URL: APP_ORIGIN, E2E_ADMIN_SUBJECT: ADMIN_SUBJECT },
  });
  return new Promise((done) => tests.on('exit', (code) => done(code ?? 1)));
}

let exitCode = 1;
try {
  exitCode = await main();
} catch (error) {
  console.error(error instanceof Error ? error.message : error);
} finally {
  await stopEverything();
}
process.exit(exitCode);
