---
autonomous: false
needs_human_state: Parked
needs_human_label: needs-human
merge_owner: reeve
extensions: [reeve]
merge_handoff_state: Awaiting Merge
max_feedback_passes: 3
---

# SpringUserFramework

The base branch is `main`.

Contributors: use GitHub Issues and open a pull request. ccmagic needs no setup or extra plugin here, and a maintainer merges.

Maintainers: work is tracked on the Linear team SUF. `tracker` is left out of this file so that an issue number means a GitHub issue; set `tracker` or `ticket_url_base` in `~/.claude/ccmagic.local.md` if you want Linear pinned. `merge_owner` and `extensions` are for automated runs, which hand each pull request to the merge gate instead of merging it.
