import { readFile, readdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import type { Loader, LoaderContext } from 'astro/loaders';

/**
 * Puts the README of every part of the tree on the site, at `modules/<name>`.
 *
 * A part is described where it lives, beside its code, and once: the README is what a person reads on GitHub and what
 * the site shows. `README.md` is the English one and `README.ru.md` the Russian one, and a part with no Russian one
 * shows the English one under `ru/`, the way any page of the site does. There is no list to add a part to.
 */

const ROOT = fileURLToPath(new URL('../../', import.meta.url));
const REPOSITORY = 'https://github.com/Kitty-Hivens/Nexira';

/** The folders that hold the parts, one part a folder below each. */
const SHELVES = ['modules', 'host', 'artifacts', 'engine', 'loaders', 'look', 'ui', 'pages', 'kernel', 'dev-tools'];
const LANGUAGES = { 'README.md': '', 'README.ru.md': 'ru/' } as const;

/** Wraps [docs], the site's own pages, and adds the READMEs after them, since a loader drops whatever it did not bring. */
export function withModuleReadmes(docs: Loader, base: string): Loader {
  return {
    ...docs,
    name: 'docs-with-module-readmes',
    async load(context) {
      await docs.load(context);
      const parts = await readmes();
      for (const readme of parts) await add(context, readme, base, new Set(parts.map((part) => part.folder)));
      context.watcher?.on('change', async (changed) => {
        const readme = (await readmes()).find((part) => path.join(ROOT, part.file) === changed);
        if (readme) await add(context, readme, base, new Set(parts.map((part) => part.folder)));
      });
      context.watcher?.add(parts.map((part) => path.join(ROOT, part.file)));
    },
  };
}

/** The parts with a README as the sidebar lists them, by name. It builds itself from the site's own folder, where these are not. */
export async function moduleItems() {
  const names = (await readmes()).filter((part) => !part.id.startsWith('ru/')).map((part) => path.posix.basename(part.folder));
  return names.sort().map((name) => ({ label: name, slug: `modules/${name}` }));
}

type Readme = { file: string; folder: string; id: string };

async function readmes(): Promise<Readme[]> {
  const found: Readme[] = [];
  for (const shelf of SHELVES) {
    const parts = await readdir(path.join(ROOT, shelf), { withFileTypes: true }).catch(() => []);
    for (const part of parts.filter((entry) => entry.isDirectory())) {
      const files = await readdir(path.join(ROOT, shelf, part.name));
      for (const [name, locale] of Object.entries(LANGUAGES)) {
        if (!files.includes(name)) continue;
        found.push({ file: `${shelf}/${part.name}/${name}`, folder: `${shelf}/${part.name}`, id: `${locale}modules/${part.name}` });
      }
    }
  }
  return found;
}

async function add(context: LoaderContext, readme: Readme, base: string, folders: Set<string>) {
  const text = await readFile(path.join(ROOT, readme.file), 'utf8');
  const heading = /^# (.+)\n+/.exec(text);
  if (!heading) throw new Error(`${readme.file} begins with no "# title", which is what its page is called`);
  const rest = text.slice(heading[0].length);
  const lead = (rest.split(/\n\s*\n/).find((block) => !block.startsWith('<')) ?? '').replace(/\s+/g, ' ').replace(/[`*]/g, '').trim();
  const body = linked(rest, readme, base, folders);
  const data = await context.parseData({
    id: readme.id,
    data: {
      title: heading[1].replace(/`/g, ''),
      description: lead,
      editUrl: `${REPOSITORY}/edit/stable/${readme.file}`,
    },
  });
  context.store.set({
    id: readme.id,
    data,
    body,
    filePath: path.relative(fileURLToPath(context.config.root), path.join(ROOT, readme.file)),
    digest: context.generateDigest(text),
    rendered: await context.renderMarkdown(body),
  });
}

/** Links that are right on GitHub made right on the site: another part's README is its page, and any other file is the file on GitHub. */
function linked(text: string, readme: Readme, base: string, folders: Set<string>): string {
  const locale = readme.id.startsWith('ru/') ? 'ru/' : '';
  // A picture is shown from the repository, since the site has no copy of it.
  const raw = `https://raw.githubusercontent.com/Kitty-Hivens/Nexira/stable/${readme.folder}/`;
  const shown = text.replace(/(<img [^>]*src=")(?!https?:)([^"]+)/g, (_, tag: string, file: string) => `${tag}${raw}${file}`);
  return shown.replace(/\]\((?!https?:|#|\/)([^)#\s]+)(#[^)\s]+)?\)/g, (_, target: string, anchor = '') => {
    const file = path.posix.normalize(path.posix.join(readme.folder, target)).replace(/\/$/, '');
    const folder = file.replace(/\/README(\.ru)?\.md$/, '');
    if (folders.has(folder)) return `](${base}/${locale}modules/${path.posix.basename(folder)}/${anchor})`;
    const page = /^docs\/src\/content\/docs\/(.+)\.mdx?$/.exec(file);
    if (page) return `](${base}/${page[1]}/${anchor})`;
    return `](${REPOSITORY}/blob/stable/${file}${anchor})`;
  });
}
