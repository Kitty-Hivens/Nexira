import { defineCollection } from 'astro:content';
import { docsLoader } from '@astrojs/starlight/loaders';
import { docsSchema } from '@astrojs/starlight/schema';
import { withModuleReadmes } from './module-readmes';

export const collections = {
  docs: defineCollection({ loader: withModuleReadmes(docsLoader(), '/Nexira'), schema: docsSchema() }),
};
