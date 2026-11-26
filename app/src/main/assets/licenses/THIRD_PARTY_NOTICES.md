# Third-party notices

The owner-authorized MIT grant in the repository's root `LICENSE` applies only
to material for which Tomer Rosenfeld owns the copyright. It does not relicense
the following bundled works or any other third-party dependency.

## DrawView

- Bundled path: `drawview/`
- Identified author/developer: Oscar Medina / Ing. Oscar G. Medina Cruz (Byox)
- Upstream recorded by the bundled build metadata: `https://github.com/ByoxCode/DrawView`
- License recorded by `drawview/build.gradle`: Apache License 2.0
- License URL recorded by the source: `http://www.apache.org/licenses/LICENSE-2.0.txt`

All existing author and license metadata in the bundled source is preserved.

## TapBarMenu and publishing helper

- Bundled path: `tapbarmenu/`
- `TapBarMenu.java` identifies Michal Drabik as its author.
- `tapbarmenu/maven-push.gradle` contains a preserved Apache License 2.0
  copyright and license notice for Chris Banes.

All existing notices are preserved. This preparation makes no ownership claim
over these files.

## Dependencies in QA 1.10-qa1 (2026-11-26)

The current build uses AndroidX AppCompat 1.6.1, Core 1.9.0,
RecyclerView 1.3.2, ConstraintLayout 2.1.4 and CardView 1.0.0;
Picasso 2.8; and Kotlin runtime support supplied by the Android build tools.
AndroidX, Picasso and Kotlin use Apache License 2.0. Transitive dependencies
retain their original licenses and notices. Build tooling is not shipped as
application functionality.

Tests use JUnit 4.13.2 (Eclipse Public License 1.0) and AndroidX Test
Runner 1.5.2, Rules 1.5.0 and Ext JUnit 1.1.5 (Apache License 2.0).
They are test-only dependencies and are not included in the application APK.

The old Support Library, Rebound, FastAdapter and Material Dialogs
references in upstream history describe the original build. The current QA
application no longer depends on those libraries.

TapBarMenu is distributed under Apache License 2.0, with Michal Drabik's
upstream attribution preserved. The local fork fixes animation detachment.
DrawView retains the license and author metadata recorded above; the local
fork fixes history, capture and view-size behavior. Neither bundled library
is relicensed by the root MIT grant.

## Font

The application bundles a subset of Noto Sans SC, licensed under the SIL
Open Font License 1.1, permitting commercial use and redistribution under
its terms. The full license is included as `Noto-OFL.txt` in the APK's
`assets/licenses/` directory. Upstream author, Apache-2.0 and third-party
notices are included there as well.
