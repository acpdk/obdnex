# Contributing

Thanks for helping. Most of this repository is written by large language models and reviewed by a person, so small, well-explained changes are the easiest to accept.

## Before you start

- Open an issue first for anything larger than a fix, so we can agree on the approach.
- Report vulnerabilities privately, as [SECURITY.md](SECURITY.md) explains, never in a public issue.
- The roadmap and design principles live in [docs/roadmap.md](docs/roadmap.md) and the known limits in [docs/debt.md](docs/debt.md).

## Pull requests

- One goal per pull request, on its own branch, with its documentation updated.
- Titles follow [Conventional Commits](https://www.conventionalcommits.org/): `feat:`, `fix:`, `docs:`, `ci:`, `chore:`. Pull requests are merged with squash.
- Say what changes, why, and how you checked it: on the simulator (`tools/sim`), on a real car, or both.
- New limits or shortcuts go in [docs/debt.md](docs/debt.md).
- User-facing text goes in `strings.xml` with every translation; see the README.
- Never commit secrets, keystores, `keystore.properties`, local paths, IP addresses or personal emails.

## Checks

The CI runs these; please run them before pushing:

```bash
./gradlew :core:test :data:lintDebug :transport:lintDebug :app:lintDebug :app:assembleDebug
python3 tools/sim/check.py
```

## License

By contributing you agree that your work is released under the [MIT license](LICENSE). Bundled data keeps its own license, see [NOTICE.md](NOTICE.md).
