# Xefy JetBrains Plugin (`io.xefy`)

JetBrains IDE support for [Xefy](https://xefy.org) (Phase 1 per `docs/IDE_PLUGIN.md` and ADR 0020).

## Features

- **Project detection & New Project | Xefy**: detects apps with `config.xf`, discovers `XEFY_HOME` / `xefy` CLI, and scaffolds new Xefy projects via `xefy create`.
- **`config.xf` and `i18n/*.xf`**: syntax highlighting, brace matching, commenting, folding, structure view, formatting, schema-driven completion from `xefy ide schema`, and live diagnostics from `xefy check --format json --stdin`.
- **Class strings & colours**: Tint completion and hover inside reported class strings (`xefy ide vocabulary`), light/dark colour swatches in the gutter, `0xAARRGGBB` colour picker swatches, unknown-class quick fixes, and canonical Tint class sorting intention.
- **Assets & `tr()` keys**: completion and Go-to-Declaration from `xefy ide assets`.
- **Run, templates & doctor**: `xefy run`, `xefy build`, and `xefy bundle` run configurations, gutter runner on `fn main`, clickable `.psm`/`.xf` console links, live templates (`col`, `row`, `box`, `btn`, `txt`, `comp`), New File templates (`Xefy Composable`, `Xefy Screen`), and **Tools | Xefy Doctor**.

## Build & Test

```bash
./gradlew test
```

Run with a local Xefy SDK checkout for integration checks:

```bash
./gradlew test -Dxefy.home=/path/to/xefy
```
