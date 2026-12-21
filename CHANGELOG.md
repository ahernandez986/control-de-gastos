# Changelog

## [0.1.0](https://github.com/ahernandez986/control-de-gastos/commits/v0.1.0) (2026-12-21)


### Features

* add contract-first API with generated client ([e023787](https://github.com/ahernandez986/control-de-gastos/commit/e023787978d9c8f2688e7f7e6ddaef29c9e982a8))
* add minimal backend with PostgreSQL 18 ([0fd0e0a](https://github.com/ahernandez986/control-de-gastos/commit/0fd0e0ae02f33ac8ac3dc5ed04f2585e03e63c19))
* add minimal Expo app with health screen ([da71344](https://github.com/ahernandez986/control-de-gastos/commit/da713442ecdbf7a7b3a1b0dba63a5f5186b856be))
* add transactional outbox for module events ([2a81814](https://github.com/ahernandez986/control-de-gastos/commit/2a818147630c8010b2f2993a0d9dc8876f3edd73))
* allow opening the backend to the local network ([5035969](https://github.com/ahernandez986/control-de-gastos/commit/50359691c51bd61c3fb460b7e772011f15beff8d))


### Bug fixes

* clarify health messages and improve accessibility ([b6779cf](https://github.com/ahernandez986/control-de-gastos/commit/b6779cfec416d11191d82e0471f47e1b7e0ea91b))
* close ways to store or log text through events ([16e18c8](https://github.com/ahernandez986/control-de-gastos/commit/16e18c8cb7f493f5860c036dc0bc84d6c2fc344e))
* cover secrets outside the project in permission rules ([e065f5c](https://github.com/ahernandez986/control-de-gastos/commit/e065f5c8f9c3584f3b98a277e40aeade3bee942c))
* keep exception messages out of logs and tighten contract tests ([bd948b9](https://github.com/ahernandez986/control-de-gastos/commit/bd948b96f4358af3a7553baedf48c7252e70c225))
* remove issue search from agent commands ([2488e8f](https://github.com/ahernandez986/control-de-gastos/commit/2488e8fd32bbeb2b6fc04c9238ec4a71e731ab52))
* report unreadable version files and correct the release docs ([4f1055b](https://github.com/ahernandez986/control-de-gastos/commit/4f1055b62042e7268e90275d360054db12fe654c))
* resolve compose file from the backend folder and document supply chain risks ([a01b71a](https://github.com/ahernandez986/control-de-gastos/commit/a01b71ad001979e2a2dccbca266795f8fe62027a))
* restrict agent issue commands to an allowlist ([7837121](https://github.com/ahernandez986/control-de-gastos/commit/78371218437dd316349fe1ea1edf5e635ced153e))


### Documentation

* add ADRs, STRIDE model, security policy, team log and Spanish README ([ad5dc2f](https://github.com/ahernandez986/control-de-gastos/commit/ad5dc2fb45d210ecbbdcb162c2e1d7b8013f69fc))
* add database role separation to the deployment task ([4888bb6](https://github.com/ahernandez986/control-de-gastos/commit/4888bb6a1ec92d87248e943ac518f9fb907680bb))
* correct ADR and security claims and extend STRIDE ([b8f0dbb](https://github.com/ahernandez986/control-de-gastos/commit/b8f0dbb44e2f178c451623e9b23822d20aa963c6))
* correct project spec and add working rules ([1764da7](https://github.com/ahernandez986/control-de-gastos/commit/1764da76e96f04709244db0d03df900eaf526e70))
* document the release process and its app key ([acd32b9](https://github.com/ahernandez986/control-de-gastos/commit/acd32b925b897676b1f4d5925020be46e0b814a2))
* note remaining PostgreSQL message risk ([327ae2f](https://github.com/ahernandez986/control-de-gastos/commit/327ae2f49a38265089ee512c0ed849320bef938a))
* note that tests could falsify the analysis input ([eea3dd4](https://github.com/ahernandez986/control-de-gastos/commit/eea3dd444de9982fc02428104a586239fbaf765c))
* record who can update main and protect release tags ([735ed0e](https://github.com/ahernandez986/control-de-gastos/commit/735ed0e21e2611c2c5843a78d15eec96b2804819))
* set PostgreSQL 18 as the project version ([3cb768d](https://github.com/ahernandez986/control-de-gastos/commit/3cb768d100b003701a8807c634fd4729d6bd117e))


### Tests

* close gaps in the architecture rules ([4d54d49](https://github.com/ahernandez986/control-de-gastos/commit/4d54d492d2048dbfb20ee6fd6c67d86c478268a3))
* enforce hexagonal and module boundaries ([f070800](https://github.com/ahernandez986/control-de-gastos/commit/f070800f726170f21005650b66f48cd5855b802e))
* give the open module fixture a second module ([fbfc21e](https://github.com/ahernandez986/control-de-gastos/commit/fbfc21e0fc6da9f0381caec0183552c03807c2d0))


### Build and dependencies

* **deps:** Bump org.apache.maven:apache-maven ([101eb0e](https://github.com/ahernandez986/control-de-gastos/commit/101eb0e8e9f0684ca898d48fe0837958e73bb0de))
* verify the Maven download checksum ([184f561](https://github.com/ahernandez986/control-de-gastos/commit/184f56144bccfe8480911157405deca3ceeb86f9))


### CI

* add CodeQL, Dependabot and pinned images ([c53e4df](https://github.com/ahernandez986/control-de-gastos/commit/c53e4dfd51bc734ddb31caf149e76987a2ce664e))
* add coverage gate and SonarQube Cloud analysis ([920bd14](https://github.com/ahernandez986/control-de-gastos/commit/920bd14c0d9c3d3a6f5a751d77d21caf0433763b))
* automate releases with release-please ([f0135f9](https://github.com/ahernandez986/control-de-gastos/commit/f0135f962cf6afb2e22a07a8c47c690a3b950c65))
* isolate SonarQube Cloud token and require coverage data ([6734cb0](https://github.com/ahernandez986/control-de-gastos/commit/6734cb0c90e9eac519228f7cbd64f4566dc337a5))
* keep the release app key in an environment limited to main ([7c0a085](https://github.com/ahernandez986/control-de-gastos/commit/7c0a0853b6e4c8423866e2c35d9a4af3d54d0aab))
* retry Maven downloads and skip updates Expo or the generator reject ([a3d74c3](https://github.com/ahernandez986/control-de-gastos/commit/a3d74c3c324065add68c8f00a78d07c6bf5016f7))
