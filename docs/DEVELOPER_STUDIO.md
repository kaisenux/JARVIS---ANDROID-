# JARVIS Developer Studio

Developer Studio can connect to a source folder selected by the user through Android's Storage Access Framework. It lists supported files, opens bounded text files, allows a proposed replacement to be edited, and exports a proposal file.

## Safety boundary
- Source access is limited to the selected folder.
- File previews are limited to 256 KB.
- The source tree is never modified by Developer Studio.
- Exported proposals are plain text snapshots, not signed patches.
- Applying changes is disabled until trusted owner authentication, server-side authorization, a reviewable diff, isolated build/test execution and rollback are implemented.
- A local preference or user-editable boolean must never be treated as owner authentication.
- JARVIS cannot patch its installed APK in place. Updates must be built separately, reviewed and installed by the user.
