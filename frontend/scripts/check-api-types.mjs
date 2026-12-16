import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const currentDir = path.dirname(fileURLToPath(import.meta.url));
const projectRoot = path.resolve(currentDir, '..');
const openApiPath = path.join(projectRoot, 'openapi', 'openapi.json');
const generatedTypesPath = path.join(projectRoot, 'src', 'lib', 'api', 'schema.generated.ts');
const openApiTypeScriptBin = path.join(
  projectRoot,
  'node_modules',
  'openapi-typescript',
  'bin',
  'cli.js',
);

if (!fs.existsSync(generatedTypesPath)) {
  process.stderr.write(
    `Missing generated types file at ${generatedTypesPath}. Run "npm run api:gen" first.\n`,
  );
  process.exit(1);
}

const currentGeneratedContent = fs.readFileSync(generatedTypesPath, 'utf8').replace(/\r\n/g, '\n');
const freshGeneratedContent = execFileSync(process.execPath, [openApiTypeScriptBin, openApiPath], {
  cwd: projectRoot,
  encoding: 'utf8',
  maxBuffer: 10 * 1024 * 1024,
}).replace(/\r\n/g, '\n');

if (currentGeneratedContent !== freshGeneratedContent) {
  process.stderr.write(
    'Generated API types are out of date with openapi/openapi.json. Run "npm run api:gen".\n',
  );
  process.exit(1);
}

process.stdout.write('API types match openapi/openapi.json.\n');
