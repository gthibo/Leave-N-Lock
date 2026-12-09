# AGENTS.md — Leave-N-Lock

**Read [`CLAUDE.md`](CLAUDE.md) first. It is the single source of truth for this repo**
(architecture, safety and security model, conventions, build and test steps, and §8
"Where we left off"). Everything in it applies to every coding agent, not only Claude.

This file is only a pointer. Don't copy `CLAUDE.md` into it, and don't add rules here:
put any change in `CLAUDE.md`, in the same change as the code it describes.

The rules that matter most, in short (`CLAUDE.md` §5 has the full version):

- Never send a command to the real car or call the real BlueLink API. Tests use
  `FakeBlueLinkClient` or Ktor `MockEngine`.
- The app only ever locks automatically. Unlock stays manual and PIN-confirmed;
  never add or loosen a path that unlocks without the PIN.
- Don't touch credentials, tokens, keystores, `local.properties` or signing secrets.
- New work goes on its own branch cut from `main`, then a PR.
