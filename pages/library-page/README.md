# library-page

Every pack a person has, as the widget `library.packs`: covers in as many columns as fit, a search, the sources, the loaders and an order over them, and a tile that adds a pack from the catalogue, from nothing or from a file.

## Using it

A document that names `nexira.library.page` brings it in. The shipped home holds the widget last.

```json
{ "kind": "library.packs", "instance_id": "library-packs-default" }
```

## What to know

- **It has no page of its own.** It had one, and the module keeps the id saved documents name. An own document gets the widget on its home once, by the step `library-at-home`.
- **What is asked of the packs is `PackListing`**, a value with no composition in it, and `listed` answers it.
- **The list is not lazy**, since the page around it scrolls. It draws 48 packs and offers the rest.
- **The widget declares a ceiling of its own.** A page that scrolls holds a widget that declares none to one window, and the list would be cut there.
- **It adds packs by the commands of `packs-api`** (`CreatePack`, `ImportPack`) and follows them in `Installs`, so leaving the page stops neither. Several can run at once.
