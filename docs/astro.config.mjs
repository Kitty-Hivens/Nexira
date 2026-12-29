import { defineConfig } from 'astro/config';
import starlight from '@astrojs/starlight';
import { moduleItems } from './src/module-readmes.ts';

export default defineConfig({
  integrations: [
    starlight({
      title: 'Nexira',
      description: 'An unofficial launcher for SMARTYcraft and almost any other Minecraft',
      // The launcher's own mark, in the ink of whichever scheme is on. Two files rather than one,
      // because a logo is rendered as an img, where the drawing is a document of its own and has no
      // colour to inherit.
      logo: {
        light: './src/assets/nexira-mark-light.svg',
        dark: './src/assets/nexira-mark-dark.svg',
      },
      favicon: '/favicon.png',
      social: [
        { icon: 'github', label: 'GitHub', href: 'https://github.com/Kitty-Hivens/Nexira' },
      ],
      editLink: {
        baseUrl: 'https://github.com/Kitty-Hivens/Nexira/edit/stable/docs/',
      },
      customCss: ['./src/styles/custom.css'],
      defaultLocale: 'root',
      locales: {
        root: { label: 'English', lang: 'en' },
        ru: { label: 'Русский', lang: 'ru' },
      },
      // Three readers, not two. Somebody who wants to play, somebody who wants to extend the
      // launcher, and somebody who wants to read its code are after different things, and the old
      // split had the widget pages answering two of them in one group.
      sidebar: [
        {
          label: 'Playing',
          translations: { ru: 'Играть' },
          items: [
            { label: 'Installation', slug: 'installation', translations: { ru: 'Установка' } },
            { label: 'Next to the official launcher', slug: 'official-launcher', translations: { ru: 'Рядом с официальным лаунчером' } },
            { label: 'Modules you add', slug: 'widgets', translations: { ru: 'Модули, которые вы ставите' } },
            { label: 'Words of your own', slug: 'translations', translations: { ru: 'Свои слова' } },
            { label: 'Troubleshooting', slug: 'troubleshooting', translations: { ru: 'Устранение неполадок' } },
            { label: 'Code signing policy', slug: 'code-signing', translations: { ru: 'Политика подписи кода' } },
          ],
        },
        {
          label: 'Extending it',
          translations: { ru: 'Расширять' },
          items: [
            { label: 'What a module is', slug: 'modules', translations: { ru: 'Что такое модуль' } },
            { label: 'Writing a widget module', slug: 'dev/widgets', translations: { ru: 'Как написать модуль виджета' } },
            { label: 'Writing an API', slug: 'dev/apis', translations: { ru: 'Как написать API' } },
            { label: 'The look, axis by axis', slug: 'look', translations: { ru: 'Внешний вид, ось за осью' } },
          ],
        },
        {
          // The READMEs of the parts themselves, gathered by src/module-readmes.ts. A part with one is here by having it.
          label: 'Using a module',
          translations: { ru: 'Пользоваться модулем' },
          items: await moduleItems(),
          collapsed: true,
        },
        {
          label: 'Under the hood',
          translations: { ru: 'Внутри' },
          items: [
            { label: 'Architecture', slug: 'dev/architecture', translations: { ru: 'Архитектура' } },
            { label: 'Building from source', slug: 'dev/building', translations: { ru: 'Сборка из исходников' } },
            { label: 'Native image', slug: 'dev/native-image', translations: { ru: 'Нативная сборка' } },
            { label: 'Signing in, and the service behind it', slug: 'dev/bridge', translations: { ru: 'Вход и сервис за ним' } },
          ],
        },
      ],
    }),
  ],
  site: 'https://kitty-hivens.github.io',
  base: '/Nexira',
});
