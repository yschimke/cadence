# Changelog

## [1.3.0](https://github.com/yschimke/cadence/compare/v1.2.0...v1.3.0) (2026-12-30)


### Bug Fixes

* make the themed launcher icon readable ([#877](https://github.com/yschimke/cadence/issues/877)) ([c68fb14](https://github.com/yschimke/cadence/commit/c68fb14753a074aa9b9e7111e3d37126c4a158d2))


### Performance Improvements

* refresh phone and Wear baseline profiles ([#873](https://github.com/yschimke/cadence/issues/873)) ([806b59b](https://github.com/yschimke/cadence/commit/806b59be9e2c4e0660f1dced63f6bbdc93175463))

## [1.2.0](https://github.com/yschimke/cadence/compare/v1.1.0...v1.2.0) (2026-12-26)


### Features

* **desktop:** open Cadence when the headphones connect ([#869](https://github.com/yschimke/cadence/issues/869)) ([6aff71a](https://github.com/yschimke/cadence/commit/6aff71a10fc81643e4efef87ee116a81d25f8f28))
* **desktop:** three-column library with a headphones panel ([#868](https://github.com/yschimke/cadence/issues/868)) ([3a6112a](https://github.com/yschimke/cadence/commit/3a6112ac4e7d3a888b2a6c9db51de9d33dbcefad))
* **web:** keep Cadence's Wasmo server code in this repository ([#862](https://github.com/yschimke/cadence/issues/862)) ([30a3152](https://github.com/yschimke/cadence/commit/30a3152ba0eb9f4c1442be6a10c4928e24182530))


### Bug Fixes

* sync downloads to headphones that are already connected ([#867](https://github.com/yschimke/cadence/issues/867)) ([819f9a3](https://github.com/yschimke/cadence/commit/819f9a35cbc77039f6c00a3faa37f7306ba32614))
* **web:** make syncing, navigation and notices work in the browser app ([#870](https://github.com/yschimke/cadence/issues/870)) ([1177c05](https://github.com/yschimke/cadence/commit/1177c0561cadee60a135286bb053e6d5abfc01c2))

## [1.1.0](https://github.com/yschimke/cadence/compare/v1.0.0...v1.1.0) (2026-12-22)


### Bug Fixes

* **wear:** fit the now playing widget to the watch's slot ([#857](https://github.com/yschimke/cadence/issues/857)) ([fbd228e](https://github.com/yschimke/cadence/commit/fbd228e143540bd5f57435014c422e6ac6245c7f))
* **wear:** stop the now playing and playlist widgets cutting off centred text ([#856](https://github.com/yschimke/cadence/issues/856)) ([8d9af03](https://github.com/yschimke/cadence/commit/8d9af03fface84cbb0fe87cff44544113f819aac))
* **wear:** stop the podcast sync widget cutting off its text ([#854](https://github.com/yschimke/cadence/issues/854)) ([7766585](https://github.com/yschimke/cadence/commit/77665859124c62425bbf91031ba2965a90fb6d02))

## [1.0.0](https://github.com/yschimke/cadence/compare/v0.1.47...v1.0.0) (2026-12-20)


### Bug Fixes

* inline preview-release-diff workflow to fix broken action pin ([#849](https://github.com/yschimke/cadence/issues/849)) ([8556fc2](https://github.com/yschimke/cadence/commit/8556fc256b056387398d9eca1d51deb970aaba9f))

## [0.1.47](https://github.com/yschimke/cadence/compare/v0.1.46...v0.1.47) (2026-12-19)


### Bug Fixes

* **deps:** update rc-players to 4.16.0 ([#837](https://github.com/yschimke/cadence/issues/837)) ([4e793c7](https://github.com/yschimke/cadence/commit/4e793c7e32e871cec383d40b7111a8d7e0525e3d))
* harden desktop OAuth CSRF/XSS, secret file permissions, Subsonic salt, and CI workflow ([#839](https://github.com/yschimke/cadence/issues/839)) ([fab6fe9](https://github.com/yschimke/cadence/commit/fab6fe929b7fe219cd752201af8bb804f824c091))


### Performance Improvements

* commit baseline profiles and schedule weekly refresh PR ([#840](https://github.com/yschimke/cadence/issues/840)) ([e0f13de](https://github.com/yschimke/cadence/commit/e0f13de4833013f50d38ef2c45815cc492e785b5))

## [0.1.46](https://github.com/yschimke/cadence/compare/v0.1.45...v0.1.46) (2026-12-18)


### Features

* list new episodes in the morning notification ([#835](https://github.com/yschimke/cadence/issues/835)) ([690ac06](https://github.com/yschimke/cadence/commit/690ac063a6f2f4bd4cf57fcb60e6c91ce7ebacf0))


### Bug Fixes

* **bluetooth:** follow the headset battery and ask for Bluetooth access ([#832](https://github.com/yschimke/cadence/issues/832)) ([06ccfd2](https://github.com/yschimke/cadence/commit/06ccfd26da514e2520a97619703cf32d5afdd373))
* **deps:** update Remote Compose to 1.0.0-alpha26 and Glance Wear to 1.0.0-alpha25 ([#836](https://github.com/yschimke/cadence/issues/836)) ([0a938c7](https://github.com/yschimke/cadence/commit/0a938c736951e518bb8d8d0053af4bf116c74137))
* listen for the package memory budget and calibrate the phone's budgets ([#833](https://github.com/yschimke/cadence/issues/833)) ([e294cd2](https://github.com/yschimke/cadence/commit/e294cd220db2aa376128812bde868941766dc61e))
* prepare overnight without a foreground service, and size the background budget for it ([#834](https://github.com/yschimke/cadence/issues/834)) ([2726ce5](https://github.com/yschimke/cadence/commit/2726ce55fd0072f040e07c28bd0250ee7972ead8))
* **preview:** freeze the Home status card's swimmer in previews ([#831](https://github.com/yschimke/cadence/issues/831)) ([c39f39b](https://github.com/yschimke/cadence/commit/c39f39b7e4771fcec7c4fdf059e7a4f28bda4cc4))
* **rcsp:** match OpenSwim replies to their request ([#829](https://github.com/yschimke/cadence/issues/829)) ([614ecbd](https://github.com/yschimke/cadence/commit/614ecbd2baf79f65addcdd3438467431f22f8be8))
* reach Bluetooth controls with a headset connected, and match the simulator to the real OpenSwim Pro ([#828](https://github.com/yschimke/cadence/issues/828)) ([a12d40d](https://github.com/yschimke/cadence/commit/a12d40dd808903639d9ee3a2d61a66188032e913))

## [0.1.45](https://github.com/yschimke/cadence/compare/v0.1.44...v0.1.45) (2026-12-13)


### Features

* log MemoryBudgetManager over-budget events with exponential backoff ([#810](https://github.com/yschimke/cadence/issues/810)) ([9143181](https://github.com/yschimke/cadence/commit/9143181ee96380638ba38d7cefce6b980a0aae8c))


### Bug Fixes

* **deps:** update coil to v3.7.0 ([#808](https://github.com/yschimke/cadence/issues/808)) ([90138cc](https://github.com/yschimke/cadence/commit/90138ccd1e1a870de8c0e8f4a379facb172f3816))
* **deps:** update dependency com.google.firebase:firebase-bom to v35.3.0 ([#817](https://github.com/yschimke/cadence/issues/817)) ([5eaaf74](https://github.com/yschimke/cadence/commit/5eaaf748e9a5c602bc11763b85ae9a65711f559a))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.30.3 ([#809](https://github.com/yschimke/cadence/issues/809)) ([788fdad](https://github.com/yschimke/cadence/commit/788fdad1876f9bf93ebf06f4d842e0b55c5c5667))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.30.4 ([#812](https://github.com/yschimke/cadence/issues/812)) ([7159de4](https://github.com/yschimke/cadence/commit/7159de404a05064bb76c982de3d0270907cf5c54))
* reset over-budget backoff after quiet period even with pending hits ([#811](https://github.com/yschimke/cadence/issues/811)) ([8087b12](https://github.com/yschimke/cadence/commit/8087b122f4c74d928bf9cde4c6fb28c533121926))


### Performance Improvements

* declare release-only perceptible and background memory budgets ([#807](https://github.com/yschimke/cadence/issues/807)) ([5dc0dc2](https://github.com/yschimke/cadence/commit/5dc0dc2928149f71dbe6dbec9a4f5162066f75eb))
* trim UI caches under Android 18 soft limits, tighten playback service, and adopt SDK 37.2 memory APIs ([#805](https://github.com/yschimke/cadence/issues/805)) ([8f3bde9](https://github.com/yschimke/cadence/commit/8f3bde9a354588b591e68a9f7580ea934753b1a8))

## [0.1.44](https://github.com/yschimke/cadence/compare/v0.1.43...v0.1.44) (2026-12-07)


### Features

* carry Download straight through to processing ([#798](https://github.com/yschimke/cadence/issues/798)) ([6c46233](https://github.com/yschimke/cadence/commit/6c46233de58017e3f19d7c72dbb9cb0f5349a2db))


### Bug Fixes

* **deps:** update livery to v0.29.0 ([#804](https://github.com/yschimke/cadence/issues/804)) ([c7a76c5](https://github.com/yschimke/cadence/commit/c7a76c51c977023501479def68d8bc737b28b5fd))
* **deps:** update rc-players to 4.7.0 (Remote Compose alpha25) ([#803](https://github.com/yschimke/cadence/issues/803)) ([4ce5b1b](https://github.com/yschimke/cadence/commit/4ce5b1b96e9dc2825b699b692c09d87503b8e9fc))

## [0.1.43](https://github.com/yschimke/cadence/compare/v0.1.42...v0.1.43) (2026-12-07)


### Features

* **app:** debug-only cadence://screen/&lt;name&gt; links to top-level screens ([#790](https://github.com/yschimke/cadence/issues/790)) ([eeeff18](https://github.com/yschimke/cadence/commit/eeeff180267a8b0900b6bd5c95d1559c4dfb8915))


### Bug Fixes

* **deps:** update androidx to v1.0.0-alpha04 ([#777](https://github.com/yschimke/cadence/issues/777)) ([26bd0ee](https://github.com/yschimke/cadence/commit/26bd0eef2d8066683e34187e0f192988d24b5953))
* **deps:** update compose-multiplatform to v1.13.0 ([#764](https://github.com/yschimke/cadence/issues/764)) ([eb38e22](https://github.com/yschimke/cadence/commit/eb38e22380322cb7e624eff36a4fdde7ebbe22b9))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.30.0 ([#773](https://github.com/yschimke/cadence/issues/773)) ([39812d4](https://github.com/yschimke/cadence/commit/39812d4f6192323aead4334a1917bcd6e9b67947))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.30.2 ([#788](https://github.com/yschimke/cadence/issues/788)) ([caa66b8](https://github.com/yschimke/cadence/commit/caa66b814580d729080491f8d8c79978f18a33c1))
* **deps:** update kotlin to v2.5.0 ([#776](https://github.com/yschimke/cadence/issues/776)) ([bfe6cae](https://github.com/yschimke/cadence/commit/bfe6caef339303407e5c87d10d0ed657a10c0475))
* **deps:** update metro to v1.6.1 ([#778](https://github.com/yschimke/cadence/issues/778)) ([dca2a92](https://github.com/yschimke/cadence/commit/dca2a92a31b794157eff29110639c9ec96e99504))
* **deps:** update remote-compose ([#779](https://github.com/yschimke/cadence/issues/779)) ([c015a5e](https://github.com/yschimke/cadence/commit/c015a5ed113d492bffc1f9829e9b1994a62a6260))
* eject USB via the drive notification, and clearer desktop copy errors ([#789](https://github.com/yschimke/cadence/issues/789)) ([acf518c](https://github.com/yschimke/cadence/commit/acf518c50bd786dfe1c35af1066d16fd89132a87))

## [0.1.42](https://github.com/yschimke/cadence/compare/v0.1.41...v0.1.42) (2026-11-30)


### Features

* report headphone copy progress to the swimmer ([#753](https://github.com/yschimke/cadence/issues/753)) ([3481a98](https://github.com/yschimke/cadence/commit/3481a98733d0e71d3f445ed0cf4fa53dcfa60967))


### Bug Fixes

* **deps:** update livery to v0.27.0 ([#754](https://github.com/yschimke/cadence/issues/754)) ([a5c03b7](https://github.com/yschimke/cadence/commit/a5c03b7c7f7ff0d7b3a03b7d9614f58ac5da76fa))
* desktop menu crash, smooth 0.5s swimmer progress, and narrower action buttons ([#752](https://github.com/yschimke/cadence/issues/752)) ([ca5e357](https://github.com/yschimke/cadence/commit/ca5e3573ef543c16abc3bc85f17e4bb831dcb0dc))
* keep Home status card height stable across sync status changes ([#732](https://github.com/yschimke/cadence/issues/732)) ([4b1b1b1](https://github.com/yschimke/cadence/commit/4b1b1b173f75406fcd275e80cb543b2fa1eb1749))

## [0.1.41](https://github.com/yschimke/cadence/compare/v0.1.40...v0.1.41) (2026-11-26)


### Bug Fixes

* bake layout spacing for Home's in-app status card ([#731](https://github.com/yschimke/cadence/issues/731)) ([9715349](https://github.com/yschimke/cadence/commit/97153490014a8a9016de7f78cac0bc740d7c3a3e))
* **deps:** update ktor to v3.6.2 ([#729](https://github.com/yschimke/cadence/issues/729)) ([e3ddd34](https://github.com/yschimke/cadence/commit/e3ddd34adac2a05b27cefd57e88ad6b095812188))

## [0.1.40](https://github.com/yschimke/cadence/compare/v0.1.39...v0.1.40) (2026-11-25)


### Features

* add Settings with headphone controls as an advanced option ([#726](https://github.com/yschimke/cadence/issues/726)) ([6338988](https://github.com/yschimke/cadence/commit/633898844752107bc64f2aa4fa63dcc8863563d6))
* draw Home's status card from Livery designs, with icon buttons ([#727](https://github.com/yschimke/cadence/issues/727)) ([b524c7f](https://github.com/yschimke/cadence/commit/b524c7f25689f154a7415d921e816d1a1c32d5af))
* drive the status card's swimmer with named remote values ([#725](https://github.com/yschimke/cadence/issues/725)) ([f26589a](https://github.com/yschimke/cadence/commit/f26589a40d12c8e7d9c1b88f3389021dc23eaecf))
* show running task progress with the status card's swimmer ([#722](https://github.com/yschimke/cadence/issues/722)) ([a65366d](https://github.com/yschimke/cadence/commit/a65366df3fb80f570591cbcd372072a65512c86b))


### Bug Fixes

* **deps:** update dependency org.robolectric:robolectric to v4.18.1 ([#724](https://github.com/yschimke/cadence/issues/724)) ([a271cb4](https://github.com/yschimke/cadence/commit/a271cb48c6726c14b81583dae7e892c8302100fc))

## [0.1.39](https://github.com/yschimke/cadence/compare/v0.1.38...v0.1.39) (2026-11-24)


### Features

* migrate password fields to OutlinedSecureTextField and animate Expandable sections ([#713](https://github.com/yschimke/cadence/issues/713)) ([cf8e251](https://github.com/yschimke/cadence/commit/cf8e25188abb0badaa91ae5256d06dfc9e254c6f))
* press Eject on the system's drive notification for Eject USB ([#707](https://github.com/yschimke/cadence/issues/707)) ([e749ce2](https://github.com/yschimke/cadence/commit/e749ce270b4b255952595152e63d72832d491f42))
* upgrade CMP Material 3 to 1.13.0-rc01 and modernize Compose motion and lifecycle ([#710](https://github.com/yschimke/cadence/issues/710)) ([0d0a3cf](https://github.com/yschimke/cadence/commit/0d0a3cfedfc41c8ce811371fdd47e6f53ed53850))


### Bug Fixes

* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.29.1 ([#715](https://github.com/yschimke/cadence/issues/715)) ([e5a6982](https://github.com/yschimke/cadence/commit/e5a698298169434caf51207c895a179043455c97))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.12.1 ([#701](https://github.com/yschimke/cadence/issues/701)) ([61c81e5](https://github.com/yschimke/cadence/commit/61c81e5d7a9972417aa02f7afeaa2106b3f82570))
* **deps:** update livery to v0.25.0 ([#706](https://github.com/yschimke/cadence/issues/706)) ([bc1d49a](https://github.com/yschimke/cadence/commit/bc1d49a9a248cc932bdf06e6505316d54300adac))
* **deps:** update livery to v0.26.0 ([#718](https://github.com/yschimke/cadence/issues/718)) ([15bfa20](https://github.com/yschimke/cadence/commit/15bfa20fd62cbae81c19bc616d14a2dd635c0d85))
* harden coroutine cancellation, lifecycle, and sync resilience ([#708](https://github.com/yschimke/cadence/issues/708)) ([46f8600](https://github.com/yschimke/cadence/commit/46f860037c9d44391cdf21703f3b7f7c551fb28f))
* offer Download/Process on Home before the headphone drive is chosen ([#705](https://github.com/yschimke/cadence/issues/705)) ([d20cdf6](https://github.com/yschimke/cadence/commit/d20cdf620dd72b78d48d6448532e432761194738))
* preserve cooperative cancellation in PodcastController and WearDataLayerGateway ([#719](https://github.com/yschimke/cadence/issues/719)) ([de04332](https://github.com/yschimke/cadence/commit/de043325a7f77e17e621318748a3cbecd51c7128))

## [0.1.38](https://github.com/yschimke/cadence/compare/v0.1.37...v0.1.38) (2026-11-23)


### Bug Fixes

* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.29.0 ([#682](https://github.com/yschimke/cadence/issues/682)) ([953451f](https://github.com/yschimke/cadence/commit/953451fb3aad18dead68095b248813a7a69b8bd5))
* mark sign-in fields as username/email/password for autofill ([#700](https://github.com/yschimke/cadence/issues/700)) ([e870eec](https://github.com/yschimke/cadence/commit/e870eecf6daa6bb50edabc5d5daa34e1c80e04e1))

## [0.1.37](https://github.com/yschimke/cadence/compare/v0.1.36...v0.1.37) (2026-11-22)


### Features

* add Audiobookshelf, Subsonic/OpenSubsonic, Jellyfin, Plex and LibriVox sources ([#696](https://github.com/yschimke/cadence/issues/696)) ([7c32db9](https://github.com/yschimke/cadence/commit/7c32db9abed7c0ee434579f049ef0834cc77388d))
* restore sign-in on a new phone via Restore Credentials ([#690](https://github.com/yschimke/cadence/issues/690)) ([8693842](https://github.com/yschimke/cadence/commit/8693842bb593067b9093a4eab48dbe4a94e37515))


### Bug Fixes

* **deps:** update compose-preview-daemon-bom to v3.28.2 with Robolectric 4.18 ([#689](https://github.com/yschimke/cadence/issues/689)) ([d58385d](https://github.com/yschimke/cadence/commit/d58385d611af10633247cc3660a78cd8c06a280d))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.12.0 ([#694](https://github.com/yschimke/cadence/issues/694)) ([e37c2e0](https://github.com/yschimke/cadence/commit/e37c2e04a4e9b2da202464be2248ebb5f9c99f05))
* **deps:** update livery to v0.22.0 ([#695](https://github.com/yschimke/cadence/issues/695)) ([bacabd5](https://github.com/yschimke/cadence/commit/bacabd5b3915671fe7817e07d8df07a16acac87f))
* retry a device-only restore-key escrow until it reaches the cloud ([#693](https://github.com/yschimke/cadence/issues/693)) ([367060b](https://github.com/yschimke/cadence/commit/367060b7da7f221e36d65ef5c2902213e5666b01))

## [0.1.36](https://github.com/yschimke/cadence/compare/v0.1.35...v0.1.36) (2026-11-21)


### Features

* keep Pocket Casts and Libro.fm together; shorter download notification and podcast UI fixes ([#686](https://github.com/yschimke/cadence/issues/686)) ([3325906](https://github.com/yschimke/cadence/commit/33259066473bb917bb2ccd18f32d0f5d9c26543d))

## [0.1.35](https://github.com/yschimke/cadence/compare/v0.1.34...v0.1.35) (2026-11-21)


### Features

* add the Libro.fm MP3 fallback, and split as is, by time or by chapter ([#683](https://github.com/yschimke/cadence/issues/683)) ([acef3ae](https://github.com/yschimke/cadence/commit/acef3ae46e8a8739486ad179f4baaf3886191775))
* one status card on Home, and clearer folders-plus-one-service sources ([#677](https://github.com/yschimke/cadence/issues/677)) ([8210f30](https://github.com/yschimke/cadence/commit/8210f30b8f768e27b7bd65ecfb7d0c3fca4ec147))
* put the status card's buttons beside the status, at 48dp ([#680](https://github.com/yschimke/cadence/issues/680)) ([466aead](https://github.com/yschimke/cadence/commit/466aeada88c40b36a67d8c5fd011242604ada638))


### Bug Fixes

* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.10.0 ([#679](https://github.com/yschimke/cadence/issues/679)) ([9235498](https://github.com/yschimke/cadence/commit/9235498e998fcdf012f175997b2fa4366870950a))
* pin swim clock in notification previews ([#681](https://github.com/yschimke/cadence/issues/681)) ([cdcf602](https://github.com/yschimke/cadence/commit/cdcf602cce374d7cde4e2eef2846674ea7aa0ca9))

## [0.1.34](https://github.com/yschimke/cadence/compare/v0.1.33...v0.1.34) (2026-11-21)


### Features

* add Libro.fm as an audiobook source ([#675](https://github.com/yschimke/cadence/issues/675)) ([67c86b0](https://github.com/yschimke/cadence/commit/67c86b0f815e48f05ee3630f4b66aae9c704d774))

## [0.1.33](https://github.com/yschimke/cadence/compare/v0.1.32...v0.1.33) (2026-11-20)


### Features

* add USB eject button opening Android Storage settings ([#661](https://github.com/yschimke/cadence/issues/661)) ([79de124](https://github.com/yschimke/cadence/commit/79de124ade43d62d70a064cca3f8b636e5be9a6b))


### Bug Fixes

* **build:** exclude compose-ai-tools checkout from verifyYschimkeBoms ([#669](https://github.com/yschimke/cadence/issues/669)) ([594ab4a](https://github.com/yschimke/cadence/commit/594ab4a62d6ba309a8f38d5a8a4eca02c7d81a89))
* **deps:** update androidx to v1.0.0-alpha03 ([#657](https://github.com/yschimke/cadence/issues/657)) ([53b3b51](https://github.com/yschimke/cadence/commit/53b3b512d9e289b1408eb69f436865d474419247))
* **deps:** update androidx-compose ([#658](https://github.com/yschimke/cadence/issues/658)) ([1785173](https://github.com/yschimke/cadence/commit/1785173b2de79ffffe9dfb5dd1016ae71910cffb))
* **deps:** update androidx-wear to v1.7.2 ([#664](https://github.com/yschimke/cadence/issues/664)) ([52e8d66](https://github.com/yschimke/cadence/commit/52e8d66425c5adb3a4da8e0bd368926152f497eb))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.28.1 ([#665](https://github.com/yschimke/cadence/issues/665)) ([377218e](https://github.com/yschimke/cadence/commit/377218eeec560c4ec379b9418f70f0f0546b40eb))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.9.0 ([#667](https://github.com/yschimke/cadence/issues/667)) ([2dd25f0](https://github.com/yschimke/cadence/commit/2dd25f0b67e3eced4d304f8fc120456c4967efb0))
* **deps:** update livery to v0.19.0 ([#642](https://github.com/yschimke/cadence/issues/642)) ([da9cc22](https://github.com/yschimke/cadence/commit/da9cc22e53c1e2ab04cf0cf6b07574a0ca6e5dee))
* **deps:** update livery to v0.20.0 ([#648](https://github.com/yschimke/cadence/issues/648)) ([adbcafe](https://github.com/yschimke/cadence/commit/adbcafe7c4dcd8cb5f74c5e4589a339ea931e75a))
* **deps:** update remote-compose ([#641](https://github.com/yschimke/cadence/issues/641)) ([d65e32a](https://github.com/yschimke/cadence/commit/d65e32a47e31ad94178029a5f4051d2e45927dbf))
* restore content:// scheme in AndroidSyncOrchestrator tree URIs ([#660](https://github.com/yschimke/cadence/issues/660)) ([8e3d0db](https://github.com/yschimke/cadence/commit/8e3d0dbcfc6c578d548c72417f1aea32d5ab4373))
* tighten Remote Compose notification body height and drop duplicate Cancel pill ([#668](https://github.com/yschimke/cadence/issues/668)) ([8b16d0b](https://github.com/yschimke/cadence/commit/8b16d0b21ce6abbe1f920d4a0122987d8f44bd78))

## [0.1.32](https://github.com/yschimke/cadence/compare/v0.1.31...v0.1.32) (2026-11-16)


### Features

* author the headphone widget, notification and swim drawing with rc-players' CMP creation API ([#613](https://github.com/yschimke/cadence/issues/613)) ([d7cb44f](https://github.com/yschimke/cadence/commit/d7cb44ff88aa01e00ada183c09836bdc9c54bb97))


### Bug Fixes

* **android:** skip main-process initialization in :notification_listener process ([#624](https://github.com/yschimke/cadence/issues/624)) ([b91e718](https://github.com/yschimke/cadence/commit/b91e718f2a186abf2ea3ff84fac894badee7edba))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.28.0 ([#633](https://github.com/yschimke/cadence/issues/633)) ([f9a73ba](https://github.com/yschimke/cadence/commit/f9a73badc6c9c81e50b5b39c4262c3adb08f743e))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.2.0 ([#614](https://github.com/yschimke/cadence/issues/614)) ([78911b7](https://github.com/yschimke/cadence/commit/78911b736abb7bcaa78ddb1c2b6fe65635e12ee9))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.5.0 ([#623](https://github.com/yschimke/cadence/issues/623)) ([2ae8265](https://github.com/yschimke/cadence/commit/2ae8265f6ca3b6047b9e888825b3880d1f513ec4))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.5.1 ([#628](https://github.com/yschimke/cadence/issues/628)) ([c501c20](https://github.com/yschimke/cadence/commit/c501c20397ad8b5356c01a4e7782447eb1a0cd7b))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.5.2 ([#631](https://github.com/yschimke/cadence/issues/631)) ([7e9e43d](https://github.com/yschimke/cadence/commit/7e9e43d1a46c3ee2e3f8e7f6f949e41fc8522256))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.6.0 ([#635](https://github.com/yschimke/cadence/issues/635)) ([6fab7d1](https://github.com/yschimke/cadence/commit/6fab7d1513ce6597bb056e638361d300ab80d7c8))
* **deps:** update livery to v0.11.0 ([#616](https://github.com/yschimke/cadence/issues/616)) ([32f0f02](https://github.com/yschimke/cadence/commit/32f0f02a939dd3fd7b499699ffd2cc4288691ea4))
* **deps:** update livery to v0.12.0 ([#626](https://github.com/yschimke/cadence/issues/626)) ([ab3701c](https://github.com/yschimke/cadence/commit/ab3701cb4d74f3801f116a73c98d43af897747ad))
* **deps:** update livery to v0.14.0 ([#630](https://github.com/yschimke/cadence/issues/630)) ([cf16701](https://github.com/yschimke/cadence/commit/cf1670132634cd049c56b03bd3e607a039d850ff))
* **deps:** update livery to v0.15.0 ([#634](https://github.com/yschimke/cadence/issues/634)) ([58a3576](https://github.com/yschimke/cadence/commit/58a35764199e98b51e61960f6c5d53ad1e0505d3))
* **deps:** update livery to v0.16.0 ([#636](https://github.com/yschimke/cadence/issues/636)) ([04922cf](https://github.com/yschimke/cadence/commit/04922cfabaeb39551c4f702cc288940c86935516))


### Performance Improvements

* **android:** apply Android memory guidance (isolate listener process, R8, ComponentCallbacks2) ([#621](https://github.com/yschimke/cadence/issues/621)) ([4b8b0d0](https://github.com/yschimke/cadence/commit/4b8b0d0c7eacdd0cd0a7e43d8933596a42947266))

## [0.1.31](https://github.com/yschimke/cadence/compare/v0.1.30...v0.1.31) (2026-11-13)


### Bug Fixes

* **deps:** update dependency com.google.firebase:firebase-bom to v35.2.0 ([#594](https://github.com/yschimke/cadence/issues/594)) ([8f25236](https://github.com/yschimke/cadence/commit/8f25236e5bc1e4b2f5b31e2b38493bfb28b02ba9))
* **deps:** update dependency com.google.gms:google-services to v4.6.0 ([#593](https://github.com/yschimke/cadence/issues/593)) ([05e14fa](https://github.com/yschimke/cadence/commit/05e14fa35b3d49e7845e45b993e99224a578b32a))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.27.5 ([#601](https://github.com/yschimke/cadence/issues/601)) ([5dce7e4](https://github.com/yschimke/cadence/commit/5dce7e429dabb4ea2e2e952eaca0cbe5af1ec909))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.27.6 ([#602](https://github.com/yschimke/cadence/issues/602)) ([3342e4f](https://github.com/yschimke/cadence/commit/3342e4f1c0b3f1e4ea8822ba5219ef76d2fbb4f3))
* **deps:** update dependency ee.schimke.composeai:compose-preview-daemon-bom to v3.27.7 ([#605](https://github.com/yschimke/cadence/issues/605)) ([e490430](https://github.com/yschimke/cadence/commit/e490430ed566cd3254d3a28c11204d8a10a1fd5f))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v2.33.0 ([#579](https://github.com/yschimke/cadence/issues/579)) ([4110991](https://github.com/yschimke/cadence/commit/4110991873ecb436fc21ed0d4552053a6b119077))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.1.0 ([#606](https://github.com/yschimke/cadence/issues/606)) ([451e533](https://github.com/yschimke/cadence/commit/451e53372ba6711ccea46d8e60eda5c7b8c17768))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v3.1.2 ([#609](https://github.com/yschimke/cadence/issues/609)) ([308a68a](https://github.com/yschimke/cadence/commit/308a68a15136406248f4f4852dcd1211b50605eb))
* **deps:** update dependency org.jetbrains.kotlinx:kotlinx-serialization-json to v1.13.0 ([#595](https://github.com/yschimke/cadence/issues/595)) ([9bf90d2](https://github.com/yschimke/cadence/commit/9bf90d2cc910939af9c0dc780bbedd9c00c2e7a5))

## [0.1.30](https://github.com/yschimke/cadence/compare/v0.1.29...v0.1.30) (2026-11-11)


### Features

* **notifications:** the progress bar is the swimmer doing one lap ([#585](https://github.com/yschimke/cadence/issues/585)) ([21d7d19](https://github.com/yschimke/cadence/commit/21d7d1949ba591890c51c9053b65428af3c2e67e))
* swap swipe directions, open folders in Files, compact notifications, empty playlists ([#591](https://github.com/yschimke/cadence/issues/591)) ([a766c07](https://github.com/yschimke/cadence/commit/a766c071c19eeccd757329383411f24dd670a02a))

## [0.1.29](https://github.com/yschimke/cadence/compare/v0.1.28...v0.1.29) (2026-11-10)


### Bug Fixes

* **deps:** update compose-ai-tools to v0.9.0 ([#583](https://github.com/yschimke/cadence/issues/583)) ([d19ea6d](https://github.com/yschimke/cadence/commit/d19ea6d4530b23e855c470893cd75d1a5bb8c2be))
* **notifications:** show the progress bar and Cancel only when a post has them ([#582](https://github.com/yschimke/cadence/issues/582)) ([13d91c3](https://github.com/yschimke/cadence/commit/13d91c39ffd2cf52735b4c5d9c266923006b94ee))
* **pocket-casts:** import playlist members missing from episodeOrder ([#589](https://github.com/yschimke/cadence/issues/589)) ([52beb85](https://github.com/yschimke/cadence/commit/52beb8542e3fe35404adb9e548c38b8bbfe7b062))
* **widgets:** lay the notification's bar and Cancel out below the title, and capture icons ([#588](https://github.com/yschimke/cadence/issues/588)) ([f297c04](https://github.com/yschimke/cadence/commit/f297c04fa584f0e7099cbcc744278ee52d334d0c))

## [0.1.28](https://github.com/yschimke/cadence/compare/v0.1.27...v0.1.28) (2026-11-10)


### Bug Fixes

* copy podcasts to Cadence/&lt;Show&gt; at the headphone drive root ([#580](https://github.com/yschimke/cadence/issues/580)) ([f0d7161](https://github.com/yschimke/cadence/commit/f0d716109a66dbf1b1caabe3d688c9c4d4403278))
* **deps:** update dependency ee.schimke.composeai:preview-annotations to v3.27.4 ([#575](https://github.com/yschimke/cadence/issues/575)) ([215903e](https://github.com/yschimke/cadence/commit/215903e1f14209acf602e87afbd3b3b90e4e4e4e))
* draw notification bodies on Android 16 and 17 ([#578](https://github.com/yschimke/cadence/issues/578)) ([41aa23f](https://github.com/yschimke/cadence/commit/41aa23f85649df7f9a98ef8a43f0ebb237192ed1))

## [0.1.27](https://github.com/yschimke/cadence/compare/v0.1.26...v0.1.27) (2026-11-09)


### Bug Fixes

* **deps:** update compose-ai-tools to v0.8.0 ([#571](https://github.com/yschimke/cadence/issues/571)) ([9a15991](https://github.com/yschimke/cadence/commit/9a159919a8d71165093650ea952abd8cc51b2476))
* **deps:** update dependency ee.schimke.composeai:rc-players-bom to v2.31.0 ([#569](https://github.com/yschimke/cadence/issues/569)) ([eaadf92](https://github.com/yschimke/cadence/commit/eaadf925c441ce500217a11486bc176f726cc31b))
* reject case-only duplicate staging paths; unpin stale doc versions ([#567](https://github.com/yschimke/cadence/issues/567)) ([4808e45](https://github.com/yschimke/cadence/commit/4808e45f082f55018b096721178dd71476bb86a4))
* wrap notification bodies so Android 17 can nest them ([#572](https://github.com/yschimke/cadence/issues/572)) ([ae878ca](https://github.com/yschimke/cadence/commit/ae878ca64b9fa7fba57a0d81071ce369a0bb3574))

## [0.1.26](https://github.com/yschimke/cadence/compare/v0.1.25...v0.1.26) (2026-11-09)


### Bug Fixes

* **deps:** update dependency ee.schimke.composeai:rc-widget-launcher to v2.30.0 ([#564](https://github.com/yschimke/cadence/issues/564)) ([9fc1b61](https://github.com/yschimke/cadence/commit/9fc1b61c0b15e5426ab1672293b0bdd2f0e183c4))
* let a reconnect copy while the storage prompt is showing ([#565](https://github.com/yschimke/cadence/issues/565)) ([d89260c](https://github.com/yschimke/cadence/commit/d89260c28f7a24e4281ede2ac850a2ecc8b4b6a6))
* offer to choose headphone storage again when a copy can't reach it ([#562](https://github.com/yschimke/cadence/issues/562)) ([7c02f03](https://github.com/yschimke/cadence/commit/7c02f03edc6f122cd3b46d47619590ee6008e882))

## [0.1.25](https://github.com/yschimke/cadence/compare/v0.1.24...v0.1.25) (2026-11-08)


### Features

* add a desktop workspace and native navigation commands ([#559](https://github.com/yschimke/cadence/issues/559)) ([07a657e](https://github.com/yschimke/cadence/commit/07a657e266b16b6e8f3eec992facd89eeeceb04b))


### Bug Fixes

* freeze podcast widget preview animation clocks ([#557](https://github.com/yschimke/cadence/issues/557)) ([550bca7](https://github.com/yschimke/cadence/commit/550bca7177e49a90a8ece77dd7cc7a7e6629fdb9))
* return desktop Library to Home reliably ([#560](https://github.com/yschimke/cadence/issues/560)) ([f974084](https://github.com/yschimke/cadence/commit/f974084c3bfdfee66a920ede1338837109091801))

## [0.1.24](https://github.com/yschimke/cadence/compare/v0.1.23...v0.1.24) (2026-11-08)


### Bug Fixes

* anchor the Manage screen's dropdowns with the current menuAnchor API ([#549](https://github.com/yschimke/cadence/issues/549)) ([7866517](https://github.com/yschimke/cadence/commit/786651715f7db12a2ac9526bd02a461c6dd2cc32))
* **deps:** update compose-ai-tools to v0.5.0 ([#554](https://github.com/yschimke/cadence/issues/554)) ([a21bb5c](https://github.com/yschimke/cadence/commit/a21bb5c8a1fb97843bd4fe887390530562bbccd9))
* **deps:** update dependency ee.schimke.composeai:rc-widget-launcher to v2.29.0 ([#552](https://github.com/yschimke/cadence/issues/552)) ([0c9bb92](https://github.com/yschimke/cadence/commit/0c9bb92199d023b51c65c69534e27dd34682f41b))
* **desktop:** ship kotlinx-coroutines-swing so Dispatchers.Main exists ([#553](https://github.com/yschimke/cadence/issues/553)) ([6079d43](https://github.com/yschimke/cadence/commit/6079d4301c9c88ff4288e76d4a58135f19c9dd6e))

## [0.1.23](https://github.com/yschimke/cadence/compare/v0.1.22...v0.1.23) (2026-11-07)


### Features

* **desktop:** app icons, X11 window class and an AUR package ([#545](https://github.com/yschimke/cadence/issues/545)) ([70c4269](https://github.com/yschimke/cadence/commit/70c4269fb88eb0b90f711b3bdfb6dacba4df11cb))
* **desktop:** publish cadence-desktop-bin to a pacman repository on GitHub Releases ([#548](https://github.com/yschimke/cadence/issues/548)) ([ecf3e9c](https://github.com/yschimke/cadence/commit/ecf3e9c192573f60ec5e72a7db2f47b6cbbf41a9))
* replace overflow menus with visible actions ([#547](https://github.com/yschimke/cadence/issues/547)) ([e93a9dd](https://github.com/yschimke/cadence/commit/e93a9ddc5b127bf9f336bd2c575960a3a95b9618))
* whole podcast list, artwork and episode details, and Remote Compose notifications ([#542](https://github.com/yschimke/cadence/issues/542)) ([92a362b](https://github.com/yschimke/cadence/commit/92a362b15552edc878bcade3b25909429610b943))


### Bug Fixes

* **deps:** update compose-ai-tools to v0.4.0 ([#544](https://github.com/yschimke/cadence/issues/544)) ([04a443f](https://github.com/yschimke/cadence/commit/04a443fec363a831aba60f5f31e9095dc59d961c))
* **deps:** update dependency ee.schimke.composeai:preview-annotations to v3.27.3 ([#538](https://github.com/yschimke/cadence/issues/538)) ([9db703c](https://github.com/yschimke/cadence/commit/9db703c3d7c6acfb009fd0d09fdf138dceee42e8))
* **deps:** update dependency ee.schimke.composeai:rc-widget-launcher to v2.27.0 ([#540](https://github.com/yschimke/cadence/issues/540)) ([5a7ddcc](https://github.com/yschimke/cadence/commit/5a7ddccfdb73ab5a7240a5ad03d5944394259100))
* **release:** attach assets with gh release upload ([#543](https://github.com/yschimke/cadence/issues/543)) ([183fd59](https://github.com/yschimke/cadence/commit/183fd599f4601e96bb4d1ff46dc2d203b1a96a66))

## [0.1.22](https://github.com/yschimke/cadence/compare/v0.1.21...v0.1.22) (2026-11-07)


### Features

* developer mode, Material 3 Expressive and fewer options for everyone else ([#535](https://github.com/yschimke/cadence/issues/535)) ([8714206](https://github.com/yschimke/cadence/commit/8714206fe55be726cf45db1ce63fb7b7bf07cc61))

## [0.1.21](https://github.com/yschimke/cadence/compare/v0.1.20...v0.1.21) (2026-11-07)


### Features

* **analytics:** firebase analytics for screens, key actions and the widgets' Livery events ([#530](https://github.com/yschimke/cadence/issues/530)) ([4cdb07f](https://github.com/yschimke/cadence/commit/4cdb07f3af5bcfe3c3cebbf6a9ff294e1e41cb6e))
* **settings:** refresh the widget designs from Settings ([#527](https://github.com/yschimke/cadence/issues/527)) ([a489de5](https://github.com/yschimke/cadence/commit/a489de5cf731f0b53e20591bf3375a60bfd92bb2))


### Bug Fixes

* **deps:** update androidx ([#503](https://github.com/yschimke/cadence/issues/503)) ([43d1613](https://github.com/yschimke/cadence/commit/43d16130c5b4583cd1b79cb0c02afb6f79ab0929))
* **deps:** update compose-ai-tools ([#526](https://github.com/yschimke/cadence/issues/526)) ([3d2fded](https://github.com/yschimke/cadence/commit/3d2fded177c66d62e13dbd1dfff7cb059cc59e37))
* **deps:** update dependency ee.schimke.composeai:rc-widget-launcher to v2.26.0 ([#532](https://github.com/yschimke/cadence/issues/532)) ([925bb89](https://github.com/yschimke/cadence/commit/925bb89f43ed994efb49734ea8068204ee4cfe34))
* **deps:** update remote-compose ([#531](https://github.com/yschimke/cadence/issues/531)) ([b56971d](https://github.com/yschimke/cadence/commit/b56971d9c6f9993dfe7c8121e1d9e5a99cfb3e25))
* **previews:** podcast screen previews render without WorkManager ([#533](https://github.com/yschimke/cadence/issues/533)) ([8aedcd7](https://github.com/yschimke/cadence/commit/8aedcd72b989e753b54a7f58609ac355babfedd0))
* **widgets:** headphone widget draws on Android 16's platform widget player ([#529](https://github.com/yschimke/cadence/issues/529)) ([18de8c3](https://github.com/yschimke/cadence/commit/18de8c343e80e1f7e423d0c006916a6f3a9393b9))

## [0.1.20](https://github.com/yschimke/cadence/compare/v0.1.19...v0.1.20) (2026-11-06)


### Features

* **widgets:** publish the widget's Livery catalog, with seasonal looks for the headphone widget and the sync card ([#521](https://github.com/yschimke/cadence/issues/521)) ([729f074](https://github.com/yschimke/cadence/commit/729f07434234aebd454eb3276574015ea7897193))

## [0.1.19](https://github.com/yschimke/cadence/compare/v0.1.18...v0.1.19) (2026-11-06)


### Features

* delete stale episodes from the headphones on sync, throttle download progress ([#518](https://github.com/yschimke/cadence/issues/518)) ([f07efd7](https://github.com/yschimke/cadence/commit/f07efd73327167182c20cf80cb7b30fa75b0bb04))
* order Home around the sync routine and show download progress and errors ([#516](https://github.com/yschimke/cadence/issues/516)) ([6d64dd3](https://github.com/yschimke/cadence/commit/6d64dd39605c53882e434fa132352be45a85f4b3))

## [0.1.18](https://github.com/yschimke/cadence/compare/v0.1.17...v0.1.18) (2026-11-05)


### Features

* draw the headphone widget from a Livery template baked into the APK ([#511](https://github.com/yschimke/cadence/issues/511)) ([8692d06](https://github.com/yschimke/cadence/commit/8692d06c15200b9d8ba4bd04af4c8b3d0c5a178b))
* prompt for Play updates, at once for testers and after a week for everyone ([#509](https://github.com/yschimke/cadence/issues/509)) ([ad328eb](https://github.com/yschimke/cadence/commit/ad328eb4f26f6530b59ddaf15d9cd9cddbc7c9ca))

## [0.1.17](https://github.com/yschimke/cadence/compare/v0.1.16...v0.1.17) (2026-11-05)


### Bug Fixes

* **release:** unblock Play publishing for phone and Wear ([#507](https://github.com/yschimke/cadence/issues/507)) ([463d574](https://github.com/yschimke/cadence/commit/463d57494a7051991e1206dd46de96aabaf742b2))

## [0.1.16](https://github.com/yschimke/cadence/compare/v0.1.15...v0.1.16) (2026-11-04)


### Features

* report caught podcast failures to Crashlytics as non-fatals ([#498](https://github.com/yschimke/cadence/issues/498)) ([caa0271](https://github.com/yschimke/cadence/commit/caa0271af7aada07ded7621e5c299de18540e73a))


### Bug Fixes

* **deps:** update compose-ai-tools ([#506](https://github.com/yschimke/cadence/issues/506)) ([4b913ba](https://github.com/yschimke/cadence/commit/4b913bad8985a8966f3ec902d93fe0944aa3cec5))

## [0.1.15](https://github.com/yschimke/cadence/compare/v0.1.14...v0.1.15) (2026-11-03)


### Features

* archive played episodes and triage Pocket Casts new releases ([#495](https://github.com/yschimke/cadence/issues/495)) ([a886812](https://github.com/yschimke/cadence/commit/a8868124cf5184bf7fe35bd522a4d33a76411850))
* explain the storage screen and require new episodes to be prepared ([#497](https://github.com/yschimke/cadence/issues/497)) ([22599a1](https://github.com/yschimke/cadence/commit/22599a1988ddc1ac01e7f41e737597423e2ac115))

## [0.1.14](https://github.com/yschimke/cadence/compare/v0.1.13...v0.1.14) (2026-11-03)


### Features

* guide first run and make plugging in the daily sync ([#493](https://github.com/yschimke/cadence/issues/493)) ([398fada](https://github.com/yschimke/cadence/commit/398fadaebd1a2168fc8a044a871007fa26d84ee3))


### Bug Fixes

* meet 48dp cloud-sync open/connect targets ([#490](https://github.com/yschimke/cadence/issues/490)) ([f956bee](https://github.com/yschimke/cadence/commit/f956bee91c439a04bdcbf0b8b44c2a0394ec901a))
* polish headphone and podcast launcher widgets ([#487](https://github.com/yschimke/cadence/issues/487)) ([31f1291](https://github.com/yschimke/cadence/commit/31f12913123ac80d149828e56457b7388ed08807))
* stop clipping cloud-sync source on small widgets ([#491](https://github.com/yschimke/cadence/issues/491)) ([3b5eeb5](https://github.com/yschimke/cadence/commit/3b5eeb57ca4b51526910a543056ceb238e4096eb))
* theme Remote Compose widgets for light and dark ([#489](https://github.com/yschimke/cadence/issues/489)) ([bf2a087](https://github.com/yschimke/cadence/commit/bf2a0879df9d218e13573c8742486ecf5bb101f5))

## [0.1.13](https://github.com/yschimke/cadence/compare/v0.1.12...v0.1.13) (2026-11-02)


### Bug Fixes

* improve podcast sync and playback experience ([#485](https://github.com/yschimke/cadence/issues/485)) ([f30e9e0](https://github.com/yschimke/cadence/commit/f30e9e059c629ed4695e641e614542cb43bf42a4))

## [0.1.12](https://github.com/yschimke/cadence/compare/v0.1.11...v0.1.12) (2026-11-01)


### Features

* improve podcast sync and headphone playback ([#477](https://github.com/yschimke/cadence/issues/477)) ([f280907](https://github.com/yschimke/cadence/commit/f2809073a5b1ebe911ec46b280eca3b571f726a5))

## [0.1.11](https://github.com/yschimke/cadence/compare/v0.1.10...v0.1.11) (2026-11-01)


### Bug Fixes

* keep swim cap hem visible ([#475](https://github.com/yschimke/cadence/issues/475)) ([f649b84](https://github.com/yschimke/cadence/commit/f649b8472287c92f8274b8384c4a97936fa3d384))
* use adaptive icons for phone and Wear ([#473](https://github.com/yschimke/cadence/issues/473)) ([b250abc](https://github.com/yschimke/cadence/commit/b250abc97f373c72c2a70598d65b130ce516630e))

## [0.1.10](https://github.com/yschimke/cadence/compare/v0.1.9...v0.1.10) (2026-11-01)


### Bug Fixes

* **build:** enable release-variant unit tests on :swimUi and :wearApp too ([#465](https://github.com/yschimke/cadence/issues/465)) ([d7c4399](https://github.com/yschimke/cadence/commit/d7c43999ab61fcbffb05c2cb222181efb451c423))
* **ci:** pin the design-artifacts CLI to a published plugin ([#462](https://github.com/yschimke/cadence/issues/462)) ([fcfee30](https://github.com/yschimke/cadence/commit/fcfee303c15cccb266a5254c57fd0af99c4d6e8d))
* **deps:** update dependency ee.schimke.composeai:preview-annotations to v3.27.1 ([#467](https://github.com/yschimke/cadence/issues/467)) ([85e1ba4](https://github.com/yschimke/cadence/commit/85e1ba46ebc1b2cde8692abe5e659916074e22ee))
* **deps:** update dependency ee.schimke.composeai:rc-widget-launcher to v2.22.0 ([#468](https://github.com/yschimke/cadence/issues/468)) ([5f827b5](https://github.com/yschimke/cadence/commit/5f827b5c3ad5459cac7f16a3d22ec73d60f99d07))
* polish Bluetooth permission recovery ([#464](https://github.com/yschimke/cadence/issues/464)) ([d9a5f72](https://github.com/yschimke/cadence/commit/d9a5f726660307e2f9540fc8ef94ed56e3442911))
* **previews:** give round Wear devices catalog breakpoints and render the debug variant everywhere ([#470](https://github.com/yschimke/cadence/issues/470)) ([46fc983](https://github.com/yschimke/cadence/commit/46fc9832cf6419fa429b8a3c853a4a3ca2c0c70f))
* refresh permissions after settings return ([#459](https://github.com/yschimke/cadence/issues/459)) ([962ef09](https://github.com/yschimke/cadence/commit/962ef097b32f8e3f27fc8905c717b3e551cc2227))

## [0.1.9](https://github.com/yschimke/cadence/compare/v0.1.8...v0.1.9) (2026-10-31)


### Bug Fixes

* **build:** swap java.net.http for OkHttp in Google sync + enable release unit tests ([#457](https://github.com/yschimke/cadence/issues/457)) ([8012f1f](https://github.com/yschimke/cadence/commit/8012f1f0d9678e0cab25d793492bac557bcf6218))
* **deps:** update dependency com.squareup.okhttp3:okhttp to v5.5.1 ([#458](https://github.com/yschimke/cadence/issues/458)) ([34204f9](https://github.com/yschimke/cadence/commit/34204f9cb5fda066735123ddd0d9db9d4e572df1))
* **widgets:** draw headphone widget icons in a canvas; Remote Compose on Android 16 again ([#455](https://github.com/yschimke/cadence/issues/455)) ([cc2a859](https://github.com/yschimke/cadence/commit/cc2a8592284f0aa3d02c2501f6d78aee52229550))

## [0.1.8](https://github.com/yschimke/cadence/compare/v0.1.7...v0.1.8) (2026-10-31)


### Features

* adaptive headphone widget and controls screen, with widget design guidelines ([#450](https://github.com/yschimke/cadence/issues/450)) ([188e65f](https://github.com/yschimke/cadence/commit/188e65f22ac6c6873c0b66ee2b26afce47f402c9))
* add capability-gated RCSP library ([#435](https://github.com/yschimke/cadence/issues/435)) ([2fa8130](https://github.com/yschimke/cadence/commit/2fa81304e36eee105d8caf6307b89ab751cbffa5))
* add OpenSwim mode and audio controls ([#441](https://github.com/yschimke/cadence/issues/441)) ([4b0d032](https://github.com/yschimke/cadence/commit/4b0d032b68e03956c4e26a2da98ec9b380922272))
* bring OpenSwim controls and a headphone widget to the phone app ([#446](https://github.com/yschimke/cadence/issues/446)) ([a8c615e](https://github.com/yschimke/cadence/commit/a8c615ee8239dfe09b7feea391cf230368af8a2e))
* **sync:** opt-in Google Drive manifest for cross-host awareness ([#437](https://github.com/yschimke/cadence/issues/437)) ([eade30e](https://github.com/yschimke/cadence/commit/eade30ec9c16734d5286b51256d074d0baf6d226))
* **sync:** wire Android Google Drive sign-in via AppAuth ([#440](https://github.com/yschimke/cadence/issues/440)) ([6cfd5a0](https://github.com/yschimke/cadence/commit/6cfd5a0b4896b5c3aab25321780f4fdaa735a9fe))
* **wear:** add capability-gated OpenSwim companion ([#439](https://github.com/yschimke/cadence/issues/439)) ([2526d97](https://github.com/yschimke/cadence/commit/2526d975ffb09912bdfba5d30652747c80972721))
* **wear:** focus each widget on one job ([#445](https://github.com/yschimke/cadence/issues/445)) ([38aa1bb](https://github.com/yschimke/cadence/commit/38aa1bbf4d2ff508ef167c40edbcce849da8cae6))
* **widgets:** swimming pool animations for launcher and Wear widgets ([#451](https://github.com/yschimke/cadence/issues/451)) ([6edcf04](https://github.com/yschimke/cadence/commit/6edcf047e7c45c10ff202007795699d72c909ad8))


### Bug Fixes

* **deps:** update androidx to v1.0.0-alpha21 ([#442](https://github.com/yschimke/cadence/issues/442)) ([4979e31](https://github.com/yschimke/cadence/commit/4979e31b97c27726b06a11a46c8d41a0fdb16139))
* **deps:** update androidx-compose to v1.0.0-alpha22 ([#443](https://github.com/yschimke/cadence/issues/443)) ([550079f](https://github.com/yschimke/cadence/commit/550079f811a210bc4fd16f3a081f4c72ebf2e7e7))
* put the AppState transform path behind a flag, off by default ([#429](https://github.com/yschimke/cadence/issues/429)) ([b7dd528](https://github.com/yschimke/cadence/commit/b7dd5280898558be37a0771018477d200b8d9049))
* **swim:** animate on Android 16 launchers; drop drawWithContent water ([#454](https://github.com/yschimke/cadence/issues/454)) ([ba0e1cc](https://github.com/yschimke/cadence/commit/ba0e1cc0626cc9f3aee783fc2ca81dcba0bd458c))
* **wear:** fill the small playlist widget and centre transport controls ([#447](https://github.com/yschimke/cadence/issues/447)) ([fef5775](https://github.com/yschimke/cadence/commit/fef577539bfc91af8b26f859913371837ff7c2a8))
* **wear:** single-row small now-playing widget, fix remote-material3 crash ([#449](https://github.com/yschimke/cadence/issues/449)) ([d1e45c0](https://github.com/yschimke/cadence/commit/d1e45c0a51c7240edc421bdac4080e36f1a2fd5b))

## [0.1.7](https://github.com/yschimke/cadence/compare/v0.1.6...v0.1.7) (2026-10-30)


### Features

* **podcasts:** sign in to Pocket Casts through the Wasmo ([#426](https://github.com/yschimke/cadence/issues/426)) ([87a8e94](https://github.com/yschimke/cadence/commit/87a8e94746d2f0b13b1bca9f4b3c938e68453922))
* **sync:** daily-run UX sweep — skip-if-same + last-synced + Add folder ([#421](https://github.com/yschimke/cadence/issues/421)) ([8744ed4](https://github.com/yschimke/cadence/commit/8744ed41ad1c82af1d582d17e4bf4c2bac958b34))


### Bug Fixes

* **sync:** require same mtime for skip + record sync success on Android ([#423](https://github.com/yschimke/cadence/issues/423)) ([d62924e](https://github.com/yschimke/cadence/commit/d62924ec038db12b918e4bae5cbc6f3fbd8e4c0d))

## [0.1.6](https://github.com/yschimke/cadence/compare/v0.1.5...v0.1.6) (2026-10-30)


### Features

* drop platform notice and hide Bluetooth where unsupported ([#410](https://github.com/yschimke/cadence/issues/410)) ([18ec4a3](https://github.com/yschimke/cadence/commit/18ec4a31d834d719912a64f919b98573362720fb))
* package the browser app as an installable Wasmo app ([#417](https://github.com/yschimke/cadence/issues/417)) ([d763627](https://github.com/yschimke/cadence/commit/d7636278abfdd09f72fc188f980a42beeff275d4))
* share Cadence's settings across browsers on Wasmo ([#418](https://github.com/yschimke/cadence/issues/418)) ([6926d69](https://github.com/yschimke/cadence/commit/6926d69791c0529072a36cd58addcc64350b8708))


### Bug Fixes

* **deps:** update dependency io.ktor:ktor-client-core to v3.6.1 ([#416](https://github.com/yschimke/cadence/issues/416)) ([d085c8f](https://github.com/yschimke/cadence/commit/d085c8f2f7f92eab2f37d20f5b8e0dbded2dfcb8))

## [0.1.5](https://github.com/yschimke/cadence/compare/v0.1.4...v0.1.5) (2026-10-28)


### Features

* content-first library home with one way to add sources ([#405](https://github.com/yschimke/cadence/issues/405)) ([468a53d](https://github.com/yschimke/cadence/commit/468a53d327f583414714068b2d316b0e895b4ffb))
* sign in to Pocket Casts and import Up Next, in progress and playlists ([#404](https://github.com/yschimke/cadence/issues/404)) ([04ec3c8](https://github.com/yschimke/cadence/commit/04ec3c88b553fd817b44b0cea122872fd126e82e))


### Bug Fixes

* **deps:** update dependency ee.schimke.composeai:rc-widget-launcher to v2.21.0 ([#407](https://github.com/yschimke/cadence/issues/407)) ([1ceaf83](https://github.com/yschimke/cadence/commit/1ceaf839c2911fb1d8e2633fb53b5d046c278bea))


### Performance Improvements

* **compose:** add contentType to lazy list items and dedupe profile lookup ([#408](https://github.com/yschimke/cadence/issues/408)) ([d0c509b](https://github.com/yschimke/cadence/commit/d0c509ba627a075652736517ea3964e9fb1953e7))

## [0.1.4](https://github.com/yschimke/cadence/compare/v0.1.3...v0.1.4) (2026-10-28)


### Features

* import podcasts from gpodder, Nextcloud, Overcast and RSS ([#403](https://github.com/yschimke/cadence/issues/403)) ([3bb2d71](https://github.com/yschimke/cadence/commit/3bb2d71a55a098187a1a2838a05f786f67136eb0))


### Bug Fixes

* read the Pocket Casts web player's playlist and episode endpoints ([#400](https://github.com/yschimke/cadence/issues/400)) ([a22ab86](https://github.com/yschimke/cadence/commit/a22ab86b5c08fbc569352f113ca9b3c73eb6a9cc))

## [0.1.3](https://github.com/yschimke/cadence/compare/v0.1.2...v0.1.3) (2026-10-27)


### Features

* add desktop and browser support with USB discovery ([#352](https://github.com/yschimke/cadence/issues/352)) ([fed18d8](https://github.com/yschimke/cadence/commit/fed18d8099e2fe3b79b604d151e0c955e352f0a8))
* add podcast preparation and safe headphone sync ([#390](https://github.com/yschimke/cadence/issues/390)) ([b8649b1](https://github.com/yschimke/cadence/commit/b8649b11bc785848e8fa42ca2ff5e75b53d88c0b))
* automate internal Play releases with Firebase telemetry ([#394](https://github.com/yschimke/cadence/issues/394)) ([fb421d4](https://github.com/yschimke/cadence/commit/fb421d46bb2925d2cff23002e3622e202873f930))
* **catalog:** add a theme-foundation showcase to the design catalog ([#109](https://github.com/yschimke/cadence/issues/109)) ([4e0f052](https://github.com/yschimke/cadence/commit/4e0f05287f1f4930d90daaea3b7a87832b5adcb8))
* **design-artifacts:** add cadence catalog spec and delivery workflow ([#108](https://github.com/yschimke/cadence/issues/108)) ([7736c33](https://github.com/yschimke/cadence/commit/7736c3390ed22fccd45e9a83c321f7dc9187f3e8))
* draw the podcast widget with Remote Compose on Android 16+ ([#397](https://github.com/yschimke/cadence/issues/397)) ([5d31293](https://github.com/yschimke/cadence/commit/5d31293def508ddbb06baad67631f37f59a9c447))
* improve podcast sync continuity and investigate Pocket Casts imports ([#392](https://github.com/yschimke/cadence/issues/392)) ([cd52bb3](https://github.com/yschimke/cadence/commit/cd52bb398de520fecf62e02cdadb61be456cf597))


### Bug Fixes

* **build:** target Java 17 bytecode for the preview render daemon ([#147](https://github.com/yschimke/cadence/issues/147)) ([d76c8d4](https://github.com/yschimke/cadence/commit/d76c8d43de0703b9f717fe63607aa1a0fb586f17))
* **deps:** consolidate dependency updates and raise compileSdk to 37 ([#247](https://github.com/yschimke/cadence/issues/247)) ([27bedf0](https://github.com/yschimke/cadence/commit/27bedf0c1fdded380e30db2b2aa8422006f17f78))
* **deps:** update androidx ([#329](https://github.com/yschimke/cadence/issues/329)) ([c305ba1](https://github.com/yschimke/cadence/commit/c305ba1271b03372ebaaadb2827faf6f6924245b))
* **deps:** update androidx ([#92](https://github.com/yschimke/cadence/issues/92)) ([190a2dc](https://github.com/yschimke/cadence/commit/190a2dcc389634c2b5a4c172ffe9e485970ee4da))
* **deps:** update dependency androidx.compose.ui:ui-text-google-fonts to v1.11.1 ([#74](https://github.com/yschimke/cadence/issues/74)) ([234e0da](https://github.com/yschimke/cadence/commit/234e0daa1b93a16597b79b0afdfde73d4fc6fbfc))
* **deps:** update dependency androidx.compose.ui:ui-text-google-fonts to v1.11.2 ([#80](https://github.com/yschimke/cadence/issues/80)) ([2932f3f](https://github.com/yschimke/cadence/commit/2932f3fb2349a24f3e7095ce63f611be380d66f2))
* **deps:** update dependency androidx.compose.ui:ui-text-google-fonts to v1.12.1 ([#301](https://github.com/yschimke/cadence/issues/301)) ([b268afd](https://github.com/yschimke/cadence/commit/b268afdbb671fb089f9e5cf81af1184f52af5f0a))
* **deps:** update dependency androidx.constraintlayout:constraintlayout to v2.2.2 ([#175](https://github.com/yschimke/cadence/issues/175)) ([3f99e40](https://github.com/yschimke/cadence/commit/3f99e4062e13e2ed85d4adae91d447ddefba8a7d))
* **deps:** update dependency androidx.datastore:datastore to v1.3.0 ([#380](https://github.com/yschimke/cadence/issues/380)) ([c430081](https://github.com/yschimke/cadence/commit/c4300814fcca1f999b6d7bdc720e468952a6c15f))
* **deps:** update dependency com.google.android.material:material to v1.14.0 ([#83](https://github.com/yschimke/cadence/issues/83)) ([769a141](https://github.com/yschimke/cadence/commit/769a14169b8b69baca858599839afebc5b8fc8ae))
* **deps:** update dependency com.squareup.okio:okio to v3.18.1 ([#158](https://github.com/yschimke/cadence/issues/158)) ([b23e911](https://github.com/yschimke/cadence/commit/b23e911918780602d6f0663f938a1c151701cb14))
* **deps:** update dependency com.squareup.okio:okio to v3.18.2 ([#284](https://github.com/yschimke/cadence/issues/284)) ([5e77cd2](https://github.com/yschimke/cadence/commit/5e77cd24e67a214731d41bd08247dfc8027dc3b3))
* **deps:** update dependency io.ktor:ktor-client-core to v3.5.0 ([#84](https://github.com/yschimke/cadence/issues/84)) ([d7f4f20](https://github.com/yschimke/cadence/commit/d7f4f2043453b7e55ebb088e1c9bf38312b16d64))
* **deps:** update dependency io.ktor:ktor-client-core to v3.5.1 ([#112](https://github.com/yschimke/cadence/issues/112)) ([aa1145f](https://github.com/yschimke/cadence/commit/aa1145fdb540c5a3e2bb2a3fc44d9ef23062f736))
* **deps:** update dependency io.ktor:ktor-client-core to v3.5.2 ([#176](https://github.com/yschimke/cadence/issues/176)) ([8368ea7](https://github.com/yschimke/cadence/commit/8368ea723cfbb3a092eac30927aa1f836509f795))
* **deps:** update dependency io.ktor:ktor-client-core to v3.6.0 ([#316](https://github.com/yschimke/cadence/issues/316)) ([1064d47](https://github.com/yschimke/cadence/commit/1064d47b227c4f9e3604a97a143d1ed7268619fb))
* **deps:** update dependency org.jetbrains.androidx.navigation:navigation-compose to v2.10.0 ([#386](https://github.com/yschimke/cadence/issues/386)) ([63c592f](https://github.com/yschimke/cadence/commit/63c592f3de8a74283be364be009f832aac848635))
* **deps:** update dependency org.jetbrains.kotlinx:kotlinx-coroutines-android to v1.11.0 ([#75](https://github.com/yschimke/cadence/issues/75)) ([f8d61ed](https://github.com/yschimke/cadence/commit/f8d61ed2e9f738456c5d9a737f39d3259e8add90))
* **deps:** update dependency org.jetbrains.kotlinx:kotlinx-serialization-json to v1.12.0 ([#373](https://github.com/yschimke/cadence/issues/373)) ([7bf3a0a](https://github.com/yschimke/cadence/commit/7bf3a0a4d19ae63f143cd511dfded713dc56c27b))
* **deps:** update kotlin to v2.4.0 ([#93](https://github.com/yschimke/cadence/issues/93)) ([64d31b3](https://github.com/yschimke/cadence/commit/64d31b3abcffb72214b2945549d3480e6b89df5a))
* **deps:** update kotlin to v2.4.10 ([#137](https://github.com/yschimke/cadence/issues/137)) ([13ec431](https://github.com/yschimke/cadence/commit/13ec431f5363ebc28d7c3e93532bb9964806f801))
* **deps:** update kotlin to v2.4.20 ([#302](https://github.com/yschimke/cadence/issues/302)) ([9eebedb](https://github.com/yschimke/cadence/commit/9eebedb84c565cff7a914320f2ebe85c7d5f2898))
* **deps:** update modernstoragestorage to v1.0.0-alpha12 ([#132](https://github.com/yschimke/cadence/issues/132)) ([81c6372](https://github.com/yschimke/cadence/commit/81c6372dccc43f7b5cd609ae384b506155be423d))
* **design-artifacts:** publish a live bundle for the cadence catalog ([#160](https://github.com/yschimke/cadence/issues/160)) ([22d8722](https://github.com/yschimke/cadence/commit/22d87223c792f6b2764b731e80ca14eee905518e))
* **devcontainer:** allow Plugin Portal artifact redirects ([#367](https://github.com/yschimke/cadence/issues/367)) ([bfa7331](https://github.com/yschimke/cadence/commit/bfa7331c376380bd2c89611d828845b045422578))
* **devcontainer:** fail provisioning errors and allow build repositories ([#366](https://github.com/yschimke/cadence/issues/366)) ([ed827e3](https://github.com/yschimke/cadence/commit/ed827e314c76dad6a40e305205c7d02914f0415b))
* remove advertising permissions from Firebase builds ([#395](https://github.com/yschimke/cadence/issues/395)) ([b2b1014](https://github.com/yschimke/cadence/commit/b2b1014b5d3501319b0172b98eabdeec6e92d7ac))
* **scripts:** render play screenshots via compose-preview CLI ([#98](https://github.com/yschimke/cadence/issues/98)) ([651a300](https://github.com/yschimke/cadence/commit/651a30051f91c12aa1c8ccbad580eca40f80b697))
* **ui:** clear up library/sync/bluetooth UX rough edges ([#57](https://github.com/yschimke/cadence/issues/57)) ([34becd2](https://github.com/yschimke/cadence/commit/34becd20a1e394a52267c63cdf2184abe400de6e))
