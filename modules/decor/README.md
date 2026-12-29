# decor

What moves over the interface and what it is seen through: fields of particles and screen effects, the launcher's own and those other modules bring through `decor-api`.

## Use

Add `nexira.decor` to the build and place its widgets in the document:

| Widget                    | What it draws                                                           |
|---------------------------|-------------------------------------------------------------------------|
| `decor.particles`         | One of the launcher's own fields, filling its place                     |
| `<module>.particles.<id>` | A field that module brought                                             |
| `effects.screen`          | Its `content` slot, through every effect the person turned on           |
| `bg.module.effects`       | The switches of the effects and their settings, for the appearance page |

## Things to know

- **An effect reaches only what stands in `effects.screen`.** The standard document puts the whole window there.
- **The first module's effect is outermost.**
- **What is set is in `settings/decor.json`**, by module and effect. It stays while the module is off.
