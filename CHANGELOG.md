# Changelog

## [0.20.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.19.0...v0.20.0) (2027-01-01)


### Features

* **auth:** create, replace and revoke the capture token ([c570803](https://github.com/ahernandez986/control-de-gastos/commit/c5708030690ab5ea2196de1bd57de4e39a32bc95))
* **auth:** limit the captures and purge what other modules keep ([afb8684](https://github.com/ahernandez986/control-de-gastos/commit/afb868434a97327eb3d73c4901d0153425881ae6))
* **ingestion:** list, complete and discard what waits for the person ([701d4af](https://github.com/ahernandez986/control-de-gastos/commit/701d4af70b2c261bbce07d106f6773532439f4d5))
* **ingestion:** receive notifications and read Banamex purchases ([34633ac](https://github.com/ahernandez986/control-de-gastos/commit/34633ac70612694a966f4ce2d2d8a9ef4b2223d8))
* **mobile:** add the screen that connects Shortcuts ([53ed195](https://github.com/ahernandez986/control-de-gastos/commit/53ed1957553e954519f585939a986c5f2b913bf7))
* **mobile:** review the notifications that could not be recorded alone ([f64a039](https://github.com/ahernandez986/control-de-gastos/commit/f64a0390311ea2975249195223eeff2e37a463f1))
* **mobile:** show the cancelled purchases and the pending cancellations ([fddae97](https://github.com/ahernandez986/control-de-gastos/commit/fddae975e4efad0d66b1db6d421df5c3622d5b4b))
* read the purchases of Banorte and cancel the ones that Banamex cancels ([6190009](https://github.com/ahernandez986/control-de-gastos/commit/6190009527148ff12c5cb43f8754bf69485ce229))
* **transactions:** give a captured purchase the category chosen for its merchant ([8a18e7a](https://github.com/ahernandez986/control-de-gastos/commit/8a18e7a3d2e3f77a76b61fe0ac7dcf8bfdbea55c))
* **transactions:** record purchases that arrive without the person ([6153cb3](https://github.com/ahernandez986/control-de-gastos/commit/6153cb35b89bbbc7f6be71f9d001bb1345ca69ee))
* **transactions:** record what the person completes from a notification ([e2e5f9c](https://github.com/ahernandez986/control-de-gastos/commit/e2e5f9c9b465cf663765afb57cd1db35cea3a264))


### Bug fixes

* **ingestion:** remove more greetings and ignore the old cancellations ([6ba0cfe](https://github.com/ahernandez986/control-de-gastos/commit/6ba0cfe49edd22e5afc8710db345397a57ffdfeb))
* **mobile:** keep the last result in view and the known date chosen ([7ee1b0e](https://github.com/ahernandez986/control-de-gastos/commit/7ee1b0ebd438d00518b044df2d5fab75cfa16290))
* **mobile:** protect a token that nobody has copied yet ([4c1d6b4](https://github.com/ahernandez986/control-de-gastos/commit/4c1d6b46e61f01c7f28feb0fd45e5e7fded5b681))
* **mobile:** say that no token is active, also after revoking one ([3477942](https://github.com/ahernandez986/control-de-gastos/commit/3477942e558a962a3be3c67753f73970ffdca483))
* **mobile:** say that the bank cancelled the purchase ([0ffb137](https://github.com/ahernandez986/control-de-gastos/commit/0ffb137482a572e28de8111bbe277eb99e12fd83))


### Documentation

* describe how the pending notifications are resolved ([ce40f70](https://github.com/ahernandez986/control-de-gastos/commit/ce40f70d1854032b4b407e196bb75561b3a91a86))
* describe the categories by merchant and measure their index ([0e7ff0a](https://github.com/ahernandez986/control-de-gastos/commit/0e7ff0a191367ae31d9ff2a5059fc24c1e6e00e7))
* describe the notifications of Banorte and the cancellations ([da3c35b](https://github.com/ahernandez986/control-de-gastos/commit/da3c35b90489e2a0267420a5c8c54dba5562c214))
* explain how notifications are received and accept ADR 0017 ([0a602e8](https://github.com/ahernandez986/control-de-gastos/commit/0a602e8cf6bb482cc50b3bacdddb1a6b9be61422))
* explain the capture token and its threats ([0aeebbd](https://github.com/ahernandez986/control-de-gastos/commit/0aeebbd9705ae7ba53c456792eab9ffb0c3e4c5f))
* plan phase 5 ([25aa966](https://github.com/ahernandez986/control-de-gastos/commit/25aa966cd6102f0f7a113a971027b62c75753e5b))
* record the reviews of Banorte and the cancellations ([7e1f876](https://github.com/ahernandez986/control-de-gastos/commit/7e1f876478b6bf63be927112773535cdb997657a))
* record the reviews of the capture token ([9eecb32](https://github.com/ahernandez986/control-de-gastos/commit/9eecb322fdeb2c4853547791aa0ae5ed90c75399))
* record the reviews of the categories by merchant ([0981073](https://github.com/ahernandez986/control-de-gastos/commit/09810730614699635c801fd65c5dc20a348a013b))
* record the reviews of the pending notifications ([20b20c1](https://github.com/ahernandez986/control-de-gastos/commit/20b20c108e1c709840c64d21b51a96caf87e460d))


### Refactoring

* **ingestion:** name the last part of a notification so that it does not look like a secret ([5d30a91](https://github.com/ahernandez986/control-de-gastos/commit/5d30a9198079275de20f0b629eb122b6ba063e5e))
* **mobile:** share the confirmation of the identity with Google ([0807010](https://github.com/ahernandez986/control-de-gastos/commit/0807010a5395d506029287adf54fdb29dbcd5637))


### Tests

* **auth:** cover the capture token and its attacks ([d908c68](https://github.com/ahernandez986/control-de-gastos/commit/d908c6881e22d2ba66a36ae415bf0a0d00453491))
* **auth:** keep capturing while a new notice is pending ([1a8d889](https://github.com/ahernandez986/control-de-gastos/commit/1a8d8899afc1be96c79ba6e1b0965ae257c440b0))
* **ingestion:** cover completing and discarding at the same time ([4828bae](https://github.com/ahernandez986/control-de-gastos/commit/4828bae871fed02c3d2f33253570b18889898a3f))
* **ingestion:** cover the notifications and their attacks ([6fd5f00](https://github.com/ahernandez986/control-de-gastos/commit/6fd5f004017b4f8e58470f66e8b03b2654ad6cff))
* **transactions:** check that a cancellation never finds the purchase of another user ([1c49ba7](https://github.com/ahernandez986/control-de-gastos/commit/1c49ba758b8ca5af1f5750dd8e82721d715da87c))
* **transactions:** cover more ways of choosing a category ([128d71e](https://github.com/ahernandez986/control-de-gastos/commit/128d71e18ed24a67ec285ed498ab006253739b58))


### CI

* run the backend tests when the app changes the capture token format ([4bff91b](https://github.com/ahernandez986/control-de-gastos/commit/4bff91b1294aa6a7858c49e7d8ddc65c1fb9ec5d))

## [0.19.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.18.0...v0.19.0) (2026-12-28)


### Features

* **api:** describe the installments of a purchase ([a22d61a](https://github.com/ahernandez986/control-de-gastos/commit/a22d61adaaf6b2e67a5a0cb9486ca6dfb41d7a02))
* **demo:** start with a purchase in installments ([23f7b0f](https://github.com/ahernandez986/control-de-gastos/commit/23f7b0f0d410281a8133484e8eb129612d31a119))
* **installments:** split a purchase and cancel what a total refund leaves ([989d967](https://github.com/ahernandez986/control-de-gastos/commit/989d9674978758b76549e7f2572e98881ad7e1e2))
* **mobile:** show the installments of the account in Inicio ([8c0fe24](https://github.com/ahernandez986/control-de-gastos/commit/8c0fe24ec96187bc5d42d2de700fecf584ce28b3))
* **mobile:** spread a purchase over months and tell its installments apart ([f9b9642](https://github.com/ahernandez986/control-de-gastos/commit/f9b9642c710bd4c11a656fa2d252a74f92eff545))
* **transactions:** allow 15 edits a day ([1cf5480](https://github.com/ahernandez986/control-de-gastos/commit/1cf5480c4c69aa275c16a57952081c6bab5ad770))
* **transactions:** count the installments in every total ([cef208f](https://github.com/ahernandez986/control-de-gastos/commit/cef208ffb793bf48928ec6be0ee134ce1c30c61b))


### Bug fixes

* **mobile:** keep long installment amounts in one line ([7c33430](https://github.com/ahernandez986/control-de-gastos/commit/7c334302cf94e6439eb76780c9954a5d8679afe1))
* **mobile:** never hide or overwrite the months that the server may have ([09dfeb0](https://github.com/ahernandez986/control-de-gastos/commit/09dfeb076da6fe99ab65d3b8620ca20b2f91c7a4))
* **transactions:** settle the refunds of a purchase in the order of their periods ([e25cc4b](https://github.com/ahernandez986/control-de-gastos/commit/e25cc4b34fc93efc4dab7d75425c31e7d603908d))


### Documentation

* close phase 4 ([51392eb](https://github.com/ahernandez986/control-de-gastos/commit/51392eb0a8631038a76730ab1bb8050b48d05bbe))
* describe the installments in the design guide ([dd0fbee](https://github.com/ahernandez986/control-de-gastos/commit/dd0fbeea876394686ca1313aec3643cca800b8ec))
* record the installments and their threats ([6cd2738](https://github.com/ahernandez986/control-de-gastos/commit/6cd2738ecdb07ffd1330c14586c59e4fbb2c7165))
* record the reviews of the installments ([3af33c0](https://github.com/ahernandez986/control-de-gastos/commit/3af33c00aebf259e57f0a351f2aa39e44c6e6bb4))
* record the reviews of the installments in the app ([d5b4a56](https://github.com/ahernandez986/control-de-gastos/commit/d5b4a56c63b064a91c81d99794ae43e567217f69))


### Tests

* **demo:** check every day what the app shows with the installment ([1042b07](https://github.com/ahernandez986/control-de-gastos/commit/1042b071f6029ebc4de691bcc7e3ba973358f6fe))

## [0.18.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.17.2...v0.18.0) (2026-12-27)


### Features

* **api:** define confirmed cutoffs and purchases moved by hand ([cedc618](https://github.com/ahernandez986/control-de-gastos/commit/cedc6180d7707f7842c21347af8c8358926da525))
* **api:** define how to list, edit and delete transactions ([6685282](https://github.com/ahernandez986/control-de-gastos/commit/6685282548aee01b011f855aa5d81d8915a981f7))
* **api:** define refunds and their purchase ([371abac](https://github.com/ahernandez986/control-de-gastos/commit/371abacbe014bb8f775a739e30572d8c0fa67823))
* **api:** describe how a purchase is recorded ([d44bbff](https://github.com/ahernandez986/control-de-gastos/commit/d44bbffe0f9821126c2f0b7906f188f5ded054da))
* **api:** describe how accounts and cards change ([54892da](https://github.com/ahernandez986/control-de-gastos/commit/54892daad56b30f8f3ebcf7952aaabcc925ca30c))
* **api:** describe the credit accounts ([cdc2380](https://github.com/ahernandez986/control-de-gastos/commit/cdc23808f1eaef9bd15ff98edf95b4113a183b5b))
* **auth:** publish version 3 of the privacy notice ([3c6adf4](https://github.com/ahernandez986/control-de-gastos/commit/3c6adf4bad8f99180419c5d0aaa868e4cd3a77ba)), closes [#109](https://github.com/ahernandez986/control-de-gastos/issues/109)
* **auth:** publish version 4 of the privacy notice ([e37240e](https://github.com/ahernandez986/control-de-gastos/commit/e37240eb7ab67a0358ac204be367a4547326946f))
* **auth:** send unexpected errors to Sentry without personal data ([b27548b](https://github.com/ahernandez986/control-de-gastos/commit/b27548bd77127c10810d46efe21e1be2b91a87f8))
* calculate the statement periods of an account ([422559d](https://github.com/ahernandez986/control-de-gastos/commit/422559d8c3a57ae12f8b9c5a54d88186362c84a8))
* **cards:** create and list credit accounts ([1428931](https://github.com/ahernandez986/control-de-gastos/commit/1428931b3aef96bd5c6058834514af6a5136e8ed))
* **cards:** edit, archive and replace accounts and cards ([974003f](https://github.com/ahernandez986/control-de-gastos/commit/974003ffc422d29c7ef6a064ed51c64a5c2f33bc))
* **demo:** start with invented accounts and transactions ([fe39aef](https://github.com/ahernandez986/control-de-gastos/commit/fe39aef6627061c8cf5aaecc2b4aca7ff36452f3))
* **mobile:** add the cards tab and the new account screens ([38ea61f](https://github.com/ahernandez986/control-de-gastos/commit/38ea61f01c643e4b7a8dd0fcb31ed776d901eeb6))
* **mobile:** complete the home screen ([57edde1](https://github.com/ahernandez986/control-de-gastos/commit/57edde1cc3062065e1744d3df23ccfeb3fca2590))
* **mobile:** confirm the real cutoff and move purchases ([2932154](https://github.com/ahernandez986/control-de-gastos/commit/2932154e802d6cfaeb18ee2adad18720099b2413))
* **mobile:** edit, archive and replace accounts and cards ([c22c29b](https://github.com/ahernandez986/control-de-gastos/commit/c22c29b6cb2a329a6d4cae2fb0cd1acf01ed6092))
* **mobile:** list, edit and delete purchases ([972296c](https://github.com/ahernandez986/control-de-gastos/commit/972296c0937f86e110b9b2e618a238318c1d6d7f))
* **mobile:** record a purchase and show the spending of the period ([b963c14](https://github.com/ahernandez986/control-de-gastos/commit/b963c14a8f5fa1bef21e7c8a51a2f562d5dc8609))
* **mobile:** record refunds and show balances in favor ([85b55ad](https://github.com/ahernandez986/control-de-gastos/commit/85b55add7d5b9d8acc1586291b71341300bbb3d7))
* **mobile:** send unexpected errors to Sentry without personal data ([581dfc0](https://github.com/ahernandez986/control-de-gastos/commit/581dfc0488d439198f8539312cc5562f604d85aa))
* **transactions:** confirm the real cutoff and move purchases ([9bc327c](https://github.com/ahernandez986/control-de-gastos/commit/9bc327c6e3e3c046006450c97b939cdab29130be))
* **transactions:** list, edit and delete purchases with their history ([7894a5d](https://github.com/ahernandez986/control-de-gastos/commit/7894a5d604ff6257826e9ece60b96a50a9bcd630))
* **transactions:** record purchases and add up each period ([12741c3](https://github.com/ahernandez986/control-de-gastos/commit/12741c3aad079ff0e554ed013ba9feee495bd26d))
* **transactions:** record refunds, alone or with their purchase ([1bb0092](https://github.com/ahernandez986/control-de-gastos/commit/1bb0092991b7f87c63433576958574b3050f4718))
* **transactions:** summarize the open period of an account ([247398c](https://github.com/ahernandez986/control-de-gastos/commit/247398cb988c8d553b95d6774b3d60d2a9d577d2))


### Bug fixes

* **auth:** tell what backups keep and what a card with transactions keeps ([1cf8489](https://github.com/ahernandez986/control-de-gastos/commit/1cf8489b1dd9f3b1cbaeb3f3997e1d043281a77c))
* **cards:** list from one view of the data and reject more expiry dates ([88402db](https://github.com/ahernandez986/control-de-gastos/commit/88402dbabd8cac2a5e679985b5b6f24f6c5f9929))
* **demo:** charge the invented subscription once a month ([6a656d7](https://github.com/ahernandez986/control-de-gastos/commit/6a656d75276263550b1386b330f36a2204ad86b4))
* keep the next cutoffs right after a confirmed one ([5c0a1a1](https://github.com/ahernandez986/control-de-gastos/commit/5c0a1a193e1ae69205f30c15b4599922cff91f64))
* **mobile:** avoid recording a purchase twice after a lost answer ([ccf62ed](https://github.com/ahernandez986/control-de-gastos/commit/ccf62ed30283c4b86857476e26e85e6480426c02))
* **mobile:** center the add button of the tab bar ([6f568db](https://github.com/ahernandez986/control-de-gastos/commit/6f568db3bd71a1a3665efd796315b8491a038fce))
* **mobile:** confirm saved refunds and explain changed purchases ([ebb6185](https://github.com/ahernandez986/control-de-gastos/commit/ebb61854b46ca2adca16308bdeebf7c4e86ac6fd))
* **mobile:** explain lost answers and where each purchase went ([eb3a46a](https://github.com/ahernandez986/control-de-gastos/commit/eb3a46ad2159a118b00083652e2e1d4156e9d6d4))
* **mobile:** keep the arrows and warn about uncertain edits ([b9f594c](https://github.com/ahernandez986/control-de-gastos/commit/b9f594ca6becd4685d40efd75ed3fe8ebc804ac2))
* **mobile:** load Inicio right after signing in ([c087811](https://github.com/ahernandez986/control-de-gastos/commit/c08781192617350e61bfb5af01f9fd5e62680fca))
* **mobile:** never show a summary that does not match the account ([dad0679](https://github.com/ahernandez986/control-de-gastos/commit/dad0679b2e7de91edcfcd73dc001b8a0b0ddff1f))
* **mobile:** never show an outdated empty list and explain each step of the form ([faf3769](https://github.com/ahernandez986/control-de-gastos/commit/faf37693d9bf51b6b0ba550711bc3904a07ae11b))
* **mobile:** tell what was saved when an answer is lost ([aa5599f](https://github.com/ahernandez986/control-de-gastos/commit/aa5599fc369cc69315ddea20825a0ea1a321c5ce))
* tell a moved cutoff from a transition one ([dc634c7](https://github.com/ahernandez986/control-de-gastos/commit/dc634c7184544e2ecf7061bebc533cc857007fd0))
* **transactions:** never print the category of a transaction ([c327663](https://github.com/ahernandez986/control-de-gastos/commit/c3276632f162c1a0d9f1a95f0c968bcd70db7b0a))
* **transactions:** reject distant dates before looking for their period ([14829b2](https://github.com/ahernandez986/control-de-gastos/commit/14829b2567931b7ef4186c6c3e27833af6ccbd87))
* **transactions:** show every purchase moved by hand that a cutoff affects ([ad2de32](https://github.com/ahernandez986/control-de-gastos/commit/ad2de328851451dd69d928afb6f3b5844ae3b27c))


### Documentation

* close phase 3 with its measurements ([37df0c7](https://github.com/ahernandez986/control-de-gastos/commit/37df0c74afc81c3f89a09c0d6cd033910e32615f))
* correct how each bank moves its cutoff ([d092dd0](https://github.com/ahernandez986/control-de-gastos/commit/d092dd059e2409d160831c2e76f7a0008df32810))
* describe purchases in the threat model and the design guide ([f42bb02](https://github.com/ahernandez986/control-de-gastos/commit/f42bb0239ab41456e575001e17fac06950ccbfbd))
* describe the confirmed cutoffs and how to try them ([910ea72](https://github.com/ahernandez986/control-de-gastos/commit/910ea725726e8e4f531a4599033f002c9170aff3))
* describe the edits of purchases in the threat model and the design guide ([77073e6](https://github.com/ahernandez986/control-de-gastos/commit/77073e620a0278bc6a4c7111b7ecb4e76013127f))
* describe the home screen and how to try it ([d88c6d6](https://github.com/ahernandez986/control-de-gastos/commit/d88c6d64615ee9b14ba32decb5c58362cfc9da76))
* describe the refunds in the threat model and the design guide ([6f18c86](https://github.com/ahernandez986/control-de-gastos/commit/6f18c864a9b86459e81af74d0b83c42a4b9755c3))
* explain confirmed cutoffs and late calendars ([5278835](https://github.com/ahernandez986/control-de-gastos/commit/52788355b67ad43b6533f24aecd543effc7e7695))
* explain how accounts and cards change ([af0299e](https://github.com/ahernandez986/control-de-gastos/commit/af0299e557e87d1bcaafb6db2339fd11a43a9af2))
* explain how the credit accounts are protected ([b69eda8](https://github.com/ahernandez986/control-de-gastos/commit/b69eda83e1fb5e460fc10876a5ebb62137a8838b))
* explain the error alerts and their threats ([7504cd2](https://github.com/ahernandez986/control-de-gastos/commit/7504cd2266d7777d9355200b2f73da2df825c7b2))
* explain the indexes of cards and transactions with their measurements ([85b3457](https://github.com/ahernandez986/control-de-gastos/commit/85b34572c4daa180d7259abfcaedf4b6f16588eb))
* explain transition cutoffs and their review ([02e7b74](https://github.com/ahernandez986/control-de-gastos/commit/02e7b743d2307efdcf2cc4ab78940a404fcec021))
* keep every captured text in sight until it is read ([a35f8d4](https://github.com/ahernandez986/control-de-gastos/commit/a35f8d4c5157f122f6b33a7908438d3fa91f9270))
* measure the remaining queries and limit what the security table promises ([220ab22](https://github.com/ahernandez986/control-de-gastos/commit/220ab2207f9fc865b35c53b6b997023bc64c8be8))
* propose calculated and numbered periods ([952c505](https://github.com/ahernandez986/control-de-gastos/commit/952c5054afb601c3d6077f91e7528232513de415))
* record the limit of the bodies and what a name can still hide ([eb2e13b](https://github.com/ahernandez986/control-de-gastos/commit/eb2e13b242932d858d1534734d7b95842b3df5be))
* record the loading failure that the owner found on the iPhone ([deb89fb](https://github.com/ahernandez986/control-de-gastos/commit/deb89fbce93a7c9d25995c3d3ab0d7ec634c4a81))
* record the review of the privacy notice ([2dbd296](https://github.com/ahernandez986/control-de-gastos/commit/2dbd2969a700635fb29b0e86411a4c1c722de8a2))
* record the review of the statement periods ([1f964f3](https://github.com/ahernandez986/control-de-gastos/commit/1f964f3ef01541026e977fa8674871261a556a01))
* record the reviews of the account changes ([6627ac3](https://github.com/ahernandez986/control-de-gastos/commit/6627ac328fc5810ae1be0bce56ef24068eedcae4))
* record the reviews of the confirmed cutoffs ([ad28610](https://github.com/ahernandez986/control-de-gastos/commit/ad286107c7c9af2d0d02f9ab4922e1d94234a8ab))
* record the reviews of the credit accounts ([0fc556e](https://github.com/ahernandez986/control-de-gastos/commit/0fc556e75ea0f9d0383bf41a8a919e7065a10407))
* record the reviews of the edits of purchases ([4d3b268](https://github.com/ahernandez986/control-de-gastos/commit/4d3b2687f73c014d4a5b79c6e3bea508e5fb88d1))
* record the reviews of the home screen ([eae09aa](https://github.com/ahernandez986/control-de-gastos/commit/eae09aab22198139a27574fa516e94c53080c5aa))
* record the reviews of the purchases ([00bec8b](https://github.com/ahernandez986/control-de-gastos/commit/00bec8b02c33823bd7b3195ba8752d724b56b9eb))
* record the reviews of the refunds ([f5cc354](https://github.com/ahernandez986/control-de-gastos/commit/f5cc354334a41d2c173cadcc3bb47a81c46d468c))
* record the rules broken on purpose ([65b3616](https://github.com/ahernandez986/control-de-gastos/commit/65b36168d3763e79059f3be9a9ddd7afe4cf468e))
* record version 3 of the privacy notice ([e7293a9](https://github.com/ahernandez986/control-de-gastos/commit/e7293a9305b0c1b62504ef9d784fd629c9ed7855))
* say exactly what the index of the refunds speeds up ([49f6e7f](https://github.com/ahernandez986/control-de-gastos/commit/49f6e7fe51bea1dd1588cf156116a7d64c7d2a80))
* simplify the scope of phases 4 to 7 ([971f492](https://github.com/ahernandez986/control-de-gastos/commit/971f49288420eccd5f70afef029536026d6978a3))


### Refactoring

* **auth:** make the hourly limit of the reports clearer ([4a1d69f](https://github.com/ahernandez986/control-de-gastos/commit/4a1d69fdf6c72527a5e39ba5498c0d0901184749))
* **cards:** compare amounts by value and endings without a pattern ([1560714](https://github.com/ahernandez986/control-de-gastos/commit/1560714c4cf58ada985787ad77ef3c98cff61938))
* **transactions:** call movement what will also be a refund ([3264d22](https://github.com/ahernandez986/control-de-gastos/commit/3264d2206ab48ef60ff74c52ac45b0c2c202528d))
* **transactions:** find the purchase of a refund without a null ([67abe23](https://github.com/ahernandez986/control-de-gastos/commit/67abe2320d018392084f5b8ba528a16fcb9632fe))


### Tests

* **auth:** check that the notice is the newest version ([27dd05a](https://github.com/ahernandez986/control-de-gastos/commit/27dd05a4e7a992730d6f1ea49b4c9cfc65b8f181))
* **cards:** tell apart which card has transactions ([5d5b962](https://github.com/ahernandez986/control-de-gastos/commit/5d5b9625170f7e634ade7e1f71240edef3acd4ec))
* declare the new routes and tables ([7b0ff93](https://github.com/ahernandez986/control-de-gastos/commit/7b0ff93611f363531d22676d61dc9cfbe8af9c74))
* give the file of a CI test fewer permissions ([b0f8603](https://github.com/ahernandez986/control-de-gastos/commit/b0f86039c9d7e111198ea9fb3ff7ce00986e7f90))
* **mobile:** check that a complete period is not called partial ([4f5e345](https://github.com/ahernandez986/control-de-gastos/commit/4f5e34511d8108ae8cdea30959314857c3f4933a))
* **mobile:** check that an accepted notice is not asked again ([89187c1](https://github.com/ahernandez986/control-de-gastos/commit/89187c11b784d86e67831633cc23fe0d317dfe2c))
* **mobile:** check the summary and the saved message after entering ([70a5b4d](https://github.com/ahernandez986/control-de-gastos/commit/70a5b4d3a0f2f9627ceae168d31d027710be2767))
* **mobile:** do not compile the Sentry library in every test ([2b6ff81](https://github.com/ahernandez986/control-de-gastos/commit/2b6ff81764a5f6a9c9001b941e6533757d84f6ca))
* **transactions:** a deleted purchase gives back its edits of the day ([16bf29d](https://github.com/ahernandez986/control-de-gastos/commit/16bf29dc085836559868815123ed5c3b01e6d5a6))
* **transactions:** check that nothing of another person counts in a summary ([9ce05cd](https://github.com/ahernandez986/control-de-gastos/commit/9ce05cde96d77f38a9056f38f43b2a804e775bc0))
* **transactions:** cover the first day near the cutoff ([3a95cc3](https://github.com/ahernandez986/control-de-gastos/commit/3a95cc343116a5192f5b7d60230b9e8c54d9de74))
* **transactions:** cover the order of a day and the edits of a night ([171a865](https://github.com/ahernandez986/control-de-gastos/commit/171a865d6994feaa7b127263602d6a07fd54e679))
* **transactions:** expect the mark of the purchases moved by hand ([6b0fb23](https://github.com/ahernandez986/control-de-gastos/commit/6b0fb23536702da4d442187407c3cb113423570d))


### Build and dependencies

* keep the Maven downloads of the image in a cache ([6098b2b](https://github.com/ahernandez986/control-de-gastos/commit/6098b2b1937202424b09398769aa3dc789467297))


### CI

* run only the jobs that a pull request can break ([4edf6a4](https://github.com/ahernandez986/control-de-gastos/commit/4edf6a407b82f4bee89ce2c9339c2f5e4900309a))

## [0.17.2](https://github.com/ahernandez986/control-de-gastos/compare/v0.17.1...v0.17.2) (2026-12-23)


### Bug fixes

* list the return address of Google in the example of .env ([7dd6380](https://github.com/ahernandez986/control-de-gastos/commit/7dd6380edb02c49b1905653d1bb771b6f6db29be))


### Documentation

* accept ADR 0013 ([d31d9ce](https://github.com/ahernandez986/control-de-gastos/commit/d31d9ce716d5c3828f0672b6f85f9bfcf1b108fe))
* close the login template and record its trial ([82c0e7e](https://github.com/ahernandez986/control-de-gastos/commit/82c0e7e5b67ecfd8e960d5d758b40f1b89c1aa47))

## [0.17.1](https://github.com/ahernandez986/control-de-gastos/compare/v0.17.0...v0.17.1) (2026-12-23)


### Bug fixes

* **app:** let another app change its identity without editing the tests ([507fe15](https://github.com/ahernandez986/control-de-gastos/commit/507fe15f4a3afccf8bde60815844be8d1593902b)), closes [#85](https://github.com/ahernandez986/control-de-gastos/issues/85)


### Refactoring

* **app:** keep the name, the logo and the welcome texts in one file ([5d63041](https://github.com/ahernandez986/control-de-gastos/commit/5d630414892080e494e141a399e9903995bd707d)), closes [#85](https://github.com/ahernandez986/control-de-gastos/issues/85)

## [0.17.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.16.0...v0.17.0) (2026-12-23)


### Features

* **auth:** read the token names and the attempt limits from the configuration ([e79d82e](https://github.com/ahernandez986/control-de-gastos/commit/e79d82ed98f3dc115fcbdb61133aa30251d1005a)), closes [#85](https://github.com/ahernandez986/control-de-gastos/issues/85)


### Bug fixes

* **auth:** read a limit period without a unit in minutes ([6d9385b](https://github.com/ahernandez986/control-de-gastos/commit/6d9385bf3c4ea95f2022f45386e5b1ca549b8083)), closes [#85](https://github.com/ahernandez986/control-de-gastos/issues/85)


### Documentation

* propose reading the values of each app from the configuration ([59116fb](https://github.com/ahernandez986/control-de-gastos/commit/59116fb27748a0ad00e0bf2ff460e682c90fae3a)), closes [#85](https://github.com/ahernandez986/control-de-gastos/issues/85)
* record the reviews of the login configuration ([e8a2c9c](https://github.com/ahernandez986/control-de-gastos/commit/e8a2c9c0d5bd11c1d97d10068271ef853bd36a0f)), closes [#85](https://github.com/ahernandez986/control-de-gastos/issues/85)

## [0.16.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.15.1...v0.16.0) (2026-12-23)


### Features

* **app:** ask for the passcode before closing other sessions ([c36035a](https://github.com/ahernandez986/control-de-gastos/commit/c36035a526435200f89e7ee838db9fc1d070d425))
* **app:** explain too many login attempts instead of showing JSON ([b0880a2](https://github.com/ahernandez986/control-de-gastos/commit/b0880a2c7c3f6ce58410c9fd6bf443c55ac547fd))
* **auth:** end sessions after 15 days and when a login code is reused ([7b792eb](https://github.com/ahernandez986/control-de-gastos/commit/7b792ebb67f1c4480cdb437de1834426e3cac262))


### Bug fixes

* **app:** keep the result of closing a session in view ([4852a61](https://github.com/ahernandez986/control-de-gastos/commit/4852a6120b4ae5fb96c5676e3d131f465050241f))
* **auth:** count the rejections on the way back from Google ([077fa55](https://github.com/ahernandez986/control-de-gastos/commit/077fa55f5e8297bd451ee0c09c7bc6f3984e5684))


### Documentation

* accept the decisions of phase 2 ([3902cf1](https://github.com/ahernandez986/control-de-gastos/commit/3902cf124824fac58bb9dc1324259d942dfda129))
* close phase 2 ([02d7206](https://github.com/ahernandez986/control-de-gastos/commit/02d7206730eda39c857408a4279e5cb45eca978a))
* record the reviews of task 2.18 ([e8736c9](https://github.com/ahernandez986/control-de-gastos/commit/e8736c97b0901e220af4a8386cfcc1c353d1f500))

## [0.15.1](https://github.com/ahernandez986/control-de-gastos/compare/v0.15.0...v0.15.1) (2026-12-23)


### Documentation

* explain how to add an isolation attack ([054251d](https://github.com/ahernandez986/control-de-gastos/commit/054251d5604917fa405a50a7e156fedb02878dc1))
* explain the isolation tests ([fd35aba](https://github.com/ahernandez986/control-de-gastos/commit/fd35abaa217605865c90ed311f72eb2b4593bd87))
* record the results of task 2.17 ([f74eaff](https://github.com/ahernandez986/control-de-gastos/commit/f74eaffc9da6778fbea497650173f5f508981eec))


### Tests

* **auth:** attack every operation from another user ([43cab5c](https://github.com/ahernandez986/control-de-gastos/commit/43cab5c7432138c02cde21fdf53f879d20a2ba45))
* **auth:** send the data of the victim in every attack ([20e4f07](https://github.com/ahernandez986/control-de-gastos/commit/20e4f070e2fd43bb260030e5c9ce6a6fe3b51248))

## [0.15.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.14.0...v0.15.0) (2026-12-23)


### Features

* **mobile:** add the security screen ([bd4ac94](https://github.com/ahernandez986/control-de-gastos/commit/bd4ac94245c86603c5a25bdae4ff305b4279cebe))
* **mobile:** ask to accept a new privacy notice ([395818c](https://github.com/ahernandez986/control-de-gastos/commit/395818cb8f0ccd2dba50f0f1c2c2010701e8099a))
* **mobile:** delete the account after confirming the identity ([0f4641f](https://github.com/ahernandez986/control-de-gastos/commit/0f4641fd065b9307289a0d68ebe8d47dce7e565d))
* **mobile:** keep the profile and ask for the identity in the session ([df02d4f](https://github.com/ahernandez986/control-de-gastos/commit/df02d4f33ce941dca3caf84a1e969139b0be01cc))
* **mobile:** show the account in settings and a banner in the demo ([5f371f3](https://github.com/ahernandez986/control-de-gastos/commit/5f371f32623356f437636d1d37b7532201b465b1))


### Bug fixes

* **mobile:** apply the reviews of the account screens ([071180b](https://github.com/ahernandez986/control-de-gastos/commit/071180b0294efccc9060d6071fdeb192472e2f7d))


### Documentation

* record the screens of task 2.16 ([f8e5b2e](https://github.com/ahernandez986/control-de-gastos/commit/f8e5b2e3941db4be6db9d72d58ce635eca4f4fde))

## [0.14.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.13.0...v0.14.0) (2026-12-23)


### Features

* **mobile:** add navigation, sign-in and the welcome screen ([f8ccf66](https://github.com/ahernandez986/control-de-gastos/commit/f8ccf66429ed6bf8932488195f6d1dde955b0f7a))


### Bug fixes

* **mobile:** bind the session to its server and apply the reviews ([064b556](https://github.com/ahernandez986/control-de-gastos/commit/064b55679c6b4503f96037875cdc5f88d5874901))
* **mobile:** keep the labels of the bar whole ([8abfa0a](https://github.com/ahernandez986/control-de-gastos/commit/8abfa0a8d5660afd9358798fe59634fe531a066f))


### Documentation

* describe the app session and record task 2.15 ([361a360](https://github.com/ahernandez986/control-de-gastos/commit/361a360ea61385f13030219c10b6b4ccb2ab5e04))
* describe the remaining risks of the app session ([7a32bcd](https://github.com/ahernandez986/control-de-gastos/commit/7a32bcd021f4b4ce8865bc4432a7af2533305b4e))
* explain the forced versions of the app ([0333fb9](https://github.com/ahernandez986/control-de-gastos/commit/0333fb9c35aae2e103c4e39b6451416f549e8e5c))
* record the reviews of task 2.15 ([5baaf61](https://github.com/ahernandez986/control-de-gastos/commit/5baaf61b9dc0429ace489d807d88d1569397afda))


### Tests

* **mobile:** sign out while a rejected request renews the session ([c3d89ff](https://github.com/ahernandez986/control-de-gastos/commit/c3d89ffb8fd852c7358297b0dcb2267e87e001b5))


### Build and dependencies

* **mobile:** use the patched css-what and domutils ([41e124c](https://github.com/ahernandez986/control-de-gastos/commit/41e124cf32dfa1fc9df9334becd4694e9ba43549))

## [0.13.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.12.0...v0.13.0) (2026-12-23)


### Features

* **api:** declare large bodies and a turned off login in the reauthentication ([343cb4e](https://github.com/ahernandez986/control-de-gastos/commit/343cb4e0f46b238d2457689ee777ad3ae9e562c2))
* **auth:** add the demo mode ([0c61cf3](https://github.com/ahernandez986/control-de-gastos/commit/0c61cf3a9c612d68351f9ecbb7c058c895e0b135))
* **auth:** require reauthentication and delete the account ([e01bc91](https://github.com/ahernandez986/control-de-gastos/commit/e01bc91977793dde3264a8f04dfe299bfc1b82ec))


### Documentation

* describe reauthentication and account deletion ([ab7ebe3](https://github.com/ahernandez986/control-de-gastos/commit/ab7ebe3c3fbf3296499a3634c42c5b357adbfeb9))
* describe the demo mode and what its limits do not prevent ([1f7ba42](https://github.com/ahernandez986/control-de-gastos/commit/1f7ba42fd1d964bf7a09ad9b5c55e67d0715f53d))
* record the reviews of task 2.13 ([7f15cd9](https://github.com/ahernandez986/control-de-gastos/commit/7f15cd9b5e40e89cddb8585ed4cb2329868a2a1b))
* record the reviews of task 2.14 ([451aafa](https://github.com/ahernandez986/control-de-gastos/commit/451aafa48d13b72c2d02bcf3550006cd5b50dd0c))


### Tests

* **auth:** cover a reused token with the login off ([7efd136](https://github.com/ahernandez986/control-de-gastos/commit/7efd1363f9ba7cab53c96722b095532e96905b0d))
* **auth:** fail the deletion at the last moment ([3d2f1f3](https://github.com/ahernandez986/control-de-gastos/commit/3d2f1f3acb7f195fc7605e76a0e186c5899af67a))

## [0.12.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.11.1...v0.12.0) (2026-12-23)


### Features

* **auth:** list security events and purge expired data ([e372d85](https://github.com/ahernandez986/control-de-gastos/commit/e372d8554c38c05a8835d68a54161498daf9b3c0))
* **auth:** publish the privacy notice and require its acceptance ([69ab2ff](https://github.com/ahernandez986/control-de-gastos/commit/69ab2ffcce63084eac020b7a31057dcf8ef81206))


### Bug fixes

* **auth:** clarify the privacy notice and reject the acceptance of a deleted user ([449ef8f](https://github.com/ahernandez986/control-de-gastos/commit/449ef8f8a365815978359b732b056d33a46e06a2))


### Documentation

* describe how the purge runs and what it locks ([fb6cef4](https://github.com/ahernandez986/control-de-gastos/commit/fb6cef4345ac1294eb22ec7da05e46c08ba63ec3))
* describe the privacy notice and what is still pending ([db87781](https://github.com/ahernandez986/control-de-gastos/commit/db87781577f8fe9023a5573ac0f5451d5eb58557))
* record the reviews of task 2.11 ([cf73b7a](https://github.com/ahernandez986/control-de-gastos/commit/cf73b7a918349b2e5c5a2d2784248062d1429c23))
* record the reviews of task 2.12 ([46fc913](https://github.com/ahernandez986/control-de-gastos/commit/46fc9133ec7bace8888b1a548ab58f29c3fc60f1))


### Refactoring

* **auth:** simplify the patterns of the privacy notice ([09d6d34](https://github.com/ahernandez986/control-de-gastos/commit/09d6d342ebcb046c9cd26fe938ddc3a389973d24))


### Tests

* **auth:** cover a rolled back event and the scheduling annotation ([583ead2](https://github.com/ahernandez986/control-de-gastos/commit/583ead2eecfc530d68b5e2dda43d4fba1197abd4))
* **auth:** prove that the purge keeps demos and the list hides expired events ([48cd072](https://github.com/ahernandez986/control-de-gastos/commit/48cd072ed6907a22ae2d157e5fed89d54f840dd9))
* **auth:** require the contact of the notice when the login is on ([efa8fd1](https://github.com/ahernandez986/control-de-gastos/commit/efa8fd1865f4f3aa44e4210fc02d26a7d45eb0a2))

## [0.11.1](https://github.com/ahernandez986/control-de-gastos/compare/v0.11.0...v0.11.1) (2026-12-22)


### Documentation

* record the login check in production ([21f7f32](https://github.com/ahernandez986/control-de-gastos/commit/21f7f327176e749dae237f335e145d5c251b151c))

## [0.11.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.10.0...v0.11.0) (2026-12-22)


### Features

* **api:** declare the answer to large bodies ([4e74550](https://github.com/ahernandez986/control-de-gastos/commit/4e74550781c69524384f9a1c345013c288fb31a8))
* **auth:** limit attempts and the size of public requests ([9132464](https://github.com/ahernandez986/control-de-gastos/commit/9132464530044a4da39af98bb97f2eaddb81086e))


### Bug fixes

* **api:** stop the public health check from waking the database ([d07c3db](https://github.com/ahernandez986/control-de-gastos/commit/d07c3db6134b0fd34ce62bad09ffc1602d647f70))


### Documentation

* record that the health check does not use the database ([73e5bb2](https://github.com/ahernandez986/control-de-gastos/commit/73e5bb2524ced9b5adec2462ee1fb9887e1b3305))
* record the attempt limits and the proxy of Render ([34fd612](https://github.com/ahernandez986/control-de-gastos/commit/34fd61212ed0004d3837ca13453c2de11373b569))
* record the cause of an intermittent test ([0a9d902](https://github.com/ahernandez986/control-de-gastos/commit/0a9d90200d1f872ef1b312a2b7e8b954716b9b32))
* record the reviews of task 2.10 ([b1e669b](https://github.com/ahernandez986/control-de-gastos/commit/b1e669bebd6ae43c93a613b761215b044222e4ff))


### Tests

* **auth:** cover the size of the counters and the order of a refresh ([058c6c8](https://github.com/ahernandez986/control-de-gastos/commit/058c6c8fcefc5a97f7f4b526e38d643f8a0a51de))
* **auth:** give each simultaneous login its own ID token ([e9025ac](https://github.com/ahernandez986/control-de-gastos/commit/e9025ace6be296f827ba004fa4ca7b4c07c985d8))

## [0.10.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.9.0...v0.10.0) (2026-12-22)


### Features

* **auth:** reject the tokens of revoked sessions at once ([241f633](https://github.com/ahernandez986/control-de-gastos/commit/241f633eed3d4bd2b9f7c67f57d08b00d5786e24))
* **auth:** rotate refresh tokens and close sessions ([347f788](https://github.com/ahernandez986/control-de-gastos/commit/347f78833068f683836dc93cdc82b2a6c3c1c58d))


### Bug fixes

* **auth:** reject a session when the answer to its commit is lost ([37894e4](https://github.com/ahernandez986/control-de-gastos/commit/37894e4b91b0e9e2909daaf14401f5f09d7d9d50))


### Documentation

* record how sessions are revoked after a restart ([8a82f71](https://github.com/ahernandez986/control-de-gastos/commit/8a82f7127463fbadc0f31e69bf69b7978346071c))
* record the reviews of task 2.9 ([46ef9fb](https://github.com/ahernandez986/control-de-gastos/commit/46ef9fb436c44780b1a3f8bf38ab6875709a5ef4))


### Tests

* **auth:** make simultaneous requests coincide ([ebed64e](https://github.com/ahernandez986/control-de-gastos/commit/ebed64ece5f1977bfe8cf3ef02ca6197e448b026))

## [0.9.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.8.0...v0.9.0) (2026-12-22)


### Features

* **auth:** allow only authorized emails to sign in ([8aac45e](https://github.com/ahernandez986/control-de-gastos/commit/8aac45ece75b9499a52aaebbcb1419066cfd7e17))


### Documentation

* accept only Gmail addresses for now in the specification ([1ef3d31](https://github.com/ahernandez986/control-de-gastos/commit/1ef3d31c5dfc5594320f5e672630dde65ef50a1b))
* explain the list of authorized emails ([611880d](https://github.com/ahernandez986/control-de-gastos/commit/611880db5ef118ab786e77b52fdf9a27caca8c04))
* record the reviews of task 2.8 ([87c8fee](https://github.com/ahernandez986/control-de-gastos/commit/87c8fee05a5288378000c670e129ddf433fb42e5))
* say how long a removed person can still enter ([6a22c82](https://github.com/ahernandez986/control-de-gastos/commit/6a22c82fee3a4e7b809591aa3caae54602489691))


### Tests

* **auth:** start the application with a missing and a wrong list of emails ([49404e2](https://github.com/ahernandez986/control-de-gastos/commit/49404e2f1ce4c874bbdcb96951dee5e72ca4ab3c))


### Build and dependencies

* pass the authorized emails to Docker Compose ([1082d10](https://github.com/ahernandez986/control-de-gastos/commit/1082d108bae95d9abb02a2fe5bd909bafdced8d3))

## [0.8.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.7.0...v0.8.0) (2026-12-22)


### Features

* **auth:** sign in with Google and a PKCE login code ([2c1cda4](https://github.com/ahernandez986/control-de-gastos/commit/2c1cda44fc5cd95d329c56066cfeb105472906b6))
* **auth:** store login codes, users and sessions ([f1ee04a](https://github.com/ahernandez986/control-de-gastos/commit/f1ee04a18a2c6ec0b677b5605c1e85e0ea883134))


### Bug fixes

* **auth:** keep the database asleep while the login is off ([12b96b1](https://github.com/ahernandez986/control-de-gastos/commit/12b96b16f3f6d551f71e3cf847ac1c6da9fe1eb6))


### Documentation

* explain the Google client and the addresses of the app ([762b1e3](https://github.com/ahernandez986/control-de-gastos/commit/762b1e3f3b4d295cce063dcd294751833b09e16d))
* list the public login routes in the threat model ([e443697](https://github.com/ahernandez986/control-de-gastos/commit/e4436976aebaa90617922863ed0e9a5a549cebf7))
* record the reviews of task 2.7 ([073da1c](https://github.com/ahernandez986/control-de-gastos/commit/073da1c567792d11dff4ab353950571e540eb0ee))


### Refactoring

* **auth:** pass the login code without a record that holds an array ([28711a1](https://github.com/ahernandez986/control-de-gastos/commit/28711a1dc03a73219d752cbd40440731e20aec17))


### Tests

* **auth:** cover the whole login with an invented Google ([2478f93](https://github.com/ahernandez986/control-de-gastos/commit/2478f9336af171356a13410259dd684538704a2c))


### Build and dependencies

* keep the login off in the smoke test ([5c50e51](https://github.com/ahernandez986/control-de-gastos/commit/5c50e5153bb87002ca25c2663c49982284ba094e))
* pass the Google client to Docker Compose ([e61a0db](https://github.com/ahernandez986/control-de-gastos/commit/e61a0db5dd0d15506977cdd658f0e4401b0a27d2))

## [0.7.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.6.0...v0.7.0) (2026-12-22)


### Features

* **auth:** sign access tokens with ES256 and require them ([93e23a5](https://github.com/ahernandez986/control-de-gastos/commit/93e23a5af4163d44164e43f085bee7d8fa381955))


### Documentation

* close the way in before replacing leaked secrets ([43850ac](https://github.com/ahernandez986/control-de-gastos/commit/43850accb92f079c614155afdd6de94c73b62c16))
* explain the signing keys and how to rotate them ([a6ed0c3](https://github.com/ahernandez986/control-de-gastos/commit/a6ed0c311f4adf297a92eca517adb723c0036d34))
* record the reviews of task 2.6 ([fe75dde](https://github.com/ahernandez986/control-de-gastos/commit/fe75dde65458ffadf15ce5d3b49cb239cc62ef60))


### Tests

* **auth:** cover expired tokens over HTTP and both published keys ([1349836](https://github.com/ahernandez986/control-de-gastos/commit/1349836734584ecd2750fb4bab1fc3092bce4052))
* **auth:** prove that a token in a cookie is ignored ([624c724](https://github.com/ahernandez986/control-de-gastos/commit/624c724f48a4a2c0ea413d670e1ecbda1614ab73))


### CI

* detect private signing keys and add a script to create them ([98061d3](https://github.com/ahernandez986/control-de-gastos/commit/98061d3229c9c41f6294b2c42f4cd4c4777b057c))

## [0.6.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.5.0...v0.6.0) (2026-12-22)


### Features

* **auth:** create the auth schema ([b18579c](https://github.com/ahernandez986/control-de-gastos/commit/b18579ca6653eeceb8084b1d6069bbc22144953d))


### Documentation

* justify the auth indexes and update the data model ([07c4b2e](https://github.com/ahernandez986/control-de-gastos/commit/07c4b2ef25cc63eb50c5b78622510389669318ec))
* make the purge safe for a login in progress ([daa7109](https://github.com/ahernandez986/control-de-gastos/commit/daa7109e57cc04fa78379d05b80edd012fbf711c))
* purge users who never complete the login ([6025110](https://github.com/ahernandez986/control-de-gastos/commit/6025110ee4e5acd8b476a2f72374f6eb8a5bafd8))
* record the reviews of task 2.5 ([722799b](https://github.com/ahernandez986/control-de-gastos/commit/722799b88d9b6e89678947fb0e8722486732141e))


### Tests

* **auth:** cover required columns and the remaining rules ([5fded95](https://github.com/ahernandez986/control-de-gastos/commit/5fded95039bbbe8ac8ea7e8baeaa55cafa9f5952))

## [0.5.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.4.0...v0.5.0) (2026-12-22)


### Features

* **api:** send the privacy notice version when the login starts ([1b87900](https://github.com/ahernandez986/control-de-gastos/commit/1b8790095fbc98820dcbc4b96dc55ee8399a7737))


### Bug fixes

* **api:** accept the privacy notice only at the code exchange ([13fe81c](https://github.com/ahernandez986/control-de-gastos/commit/13fe81c8e0c1890396d22a2b254ac6776b17100f))


### Documentation

* cover a forged acceptance of the privacy notice ([bfe4130](https://github.com/ahernandez986/control-de-gastos/commit/bfe41301cbab083da9b70b5c09cae575566e7a32))
* record the decision on the privacy notice version ([10d4216](https://github.com/ahernandez986/control-de-gastos/commit/10d4216a6a5016267d6a86a5e5cb445c45128188))

## [0.4.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.3.1...v0.4.0) (2026-12-22)


### Features

* **api:** define the auth contract ([12dff56](https://github.com/ahernandez986/control-de-gastos/commit/12dff56dc98fa5fe83d575f500835a268bd9f1ce))


### Bug fixes

* **api:** declare the attempt limit on every route with a session ([13cdb1b](https://github.com/ahernandez986/control-de-gastos/commit/13cdb1b89bdfd38ea31f0e133af4cecf84f4d3fd))


### Documentation

* apply the approved texts on events, demo and phase 0 ([7320b2a](https://github.com/ahernandez986/control-de-gastos/commit/7320b2affc543e9a044a9cce9bb99edd2de47233))
* record the decisions and reviews of task 2.4 ([130d68b](https://github.com/ahernandez986/control-de-gastos/commit/130d68b8d8ac0db97a2ca72ec23dc3cac2dfee2b))


### Tests

* **api:** check the contract rules and the operations not built yet ([85e0874](https://github.com/ahernandez986/control-de-gastos/commit/85e08742698fa3df2abed10d44aef52473f7b799))

## [0.3.1](https://github.com/ahernandez986/control-de-gastos/compare/v0.3.0...v0.3.1) (2026-12-22)


### Documentation

* add the phase 2 threats and accepted risks ([5f105e7](https://github.com/ahernandez986/control-de-gastos/commit/5f105e7b298ed59872e094a410380df74b953d26))
* close the gaps that the reviews found in the phase 2 decisions ([df8b669](https://github.com/ahernandez986/control-de-gastos/commit/df8b6692c4230686f7eb999360c719c8645ad278))
* cover an exposed database and reuse over the limit ([8f0f091](https://github.com/ahernandez986/control-de-gastos/commit/8f0f0914bac8a08fbfd28806880da69a77d380db))
* propose the phase 2 architecture decisions ([592f5be](https://github.com/ahernandez986/control-de-gastos/commit/592f5be466a0539f5efd93b6f08ca814c987c1a8))
* record the owner decisions of task 2.3 ([9f023c5](https://github.com/ahernandez986/control-de-gastos/commit/9f023c549c21abe4403b662914683907daac5721))
* record the reviews of task 2.3 ([f7260ce](https://github.com/ahernandez986/control-de-gastos/commit/f7260cea209db81e5ef49af760d8038fb40ff057))
* settle reauthentication in the specification ([d464fe5](https://github.com/ahernandez986/control-de-gastos/commit/d464fe50f1ccccf830f39907ced0847fd3409082))

## [0.3.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.2.2...v0.3.0) (2026-12-22)


### Features

* **mobile:** take the theme from the mockups ([3d4ef5d](https://github.com/ahernandez986/control-de-gastos/commit/3d4ef5d9bcc04aff80840f06f12f39a0cd95c2b1))


### Bug fixes

* **mobile:** add the text sizes and spacing missing from the theme ([4797f31](https://github.com/ahernandez986/control-de-gastos/commit/4797f3192f7fd368e24cbf0511894b48bcc276de))


### Documentation

* add the visual guide ([b1d8aa9](https://github.com/ahernandez986/control-de-gastos/commit/b1d8aa998c5e96245ea235915b2352627db8b544))
* correct the proposed mockups and the guide after review ([b53c1d3](https://github.com/ahernandez986/control-de-gastos/commit/b53c1d362149caad0f2689190b379c6a433d4dcd))
* propose the missing mockups and use an invented name ([cbef6e1](https://github.com/ahernandez986/control-de-gastos/commit/cbef6e1f9eb068ecb3ef47daa04d8b488e360a45))
* record the reviews of the theme ([e383ddc](https://github.com/ahernandez986/control-de-gastos/commit/e383ddc6da37bb8ae281104dfe17f3ee62f121cd))

## [0.2.2](https://github.com/ahernandez986/control-de-gastos/compare/v0.2.1...v0.2.2) (2026-12-22)


### Bug fixes

* accept only private Expo Go addresses on the reauthentication page ([60f52a9](https://github.com/ahernandez986/control-de-gastos/commit/60f52a94ea8f4c05e27bbd155d4b40aea0c9a6d4))
* rebuild the reauthentication return address from numbers ([f0326a4](https://github.com/ahernandez986/control-de-gastos/commit/f0326a4f6776015009b697cc6420ff9421290e5b))


### Documentation

* make the reauthentication record match what was observed ([41596c7](https://github.com/ahernandez986/control-de-gastos/commit/41596c701d4a73c663b3b97daaa5cee6ac9454dd))
* propose a temporary RA-01 exception for the reauthentication test ([e12aba0](https://github.com/ahernandez986/control-de-gastos/commit/e12aba030f769388f388e3b5b9e93e97b20692d8))
* record that the ephemeral session forces a new Google login ([5065125](https://github.com/ahernandez986/control-de-gastos/commit/5065125a11415156299163814c72a7e514f75c49)), closes [#39](https://github.com/ahernandez986/control-de-gastos/issues/39)
* record the approval of the temporary RA-01 exception ([a65bbc5](https://github.com/ahernandez986/control-de-gastos/commit/a65bbc5d5592fd063589544470d89b0af8ef3e40))
* record the phase 2 owner decisions ([ccdd7ff](https://github.com/ahernandez986/control-de-gastos/commit/ccdd7ff2bcd5524f16706bda82b662636d8c0b8b))
* withdraw the temporary RA-01 exception ([52bfe0a](https://github.com/ahernandez986/control-de-gastos/commit/52bfe0afa75e12c2581895a2ccf6f48e80fac21b))

## [0.2.1](https://github.com/ahernandez986/control-de-gastos/compare/v0.2.0...v0.2.1) (2026-12-21)


### Documentation

* close phase 1 with its metrics, decisions and open risks ([fc03d3b](https://github.com/ahernandez986/control-de-gastos/commit/fc03d3bc2f3cb0c9e05b16ad30bb0958a355bc45))
* correct the plist alert entry ([a763900](https://github.com/ahernandez986/control-de-gastos/commit/a7639003140f895d93b4e58816aab9f1b3416c71))
* record that Shortcuts survives the cold start ([36467ba](https://github.com/ahernandez986/control-de-gastos/commit/36467ba59ecce5de5d7f733b857e1ec3349517b4))

## [0.2.0](https://github.com/ahernandez986/control-de-gastos/compare/v0.1.0...v0.2.0) (2026-12-21)


### Features

* separate the migration and application database roles ([436b97e](https://github.com/ahernandez986/control-de-gastos/commit/436b97ebd2e13f60f483e40eac73ac150570499d))


### Bug fixes

* check the CONNECT grant, test with a non-superuser owner and exit on out of memory ([8279649](https://github.com/ahernandez986/control-de-gastos/commit/8279649d2528cd79860cb5a5ad1e9c1b06fa9280))
* fail the start when the application role is missing and test each grant ([800ff04](https://github.com/ahernandez986/control-de-gastos/commit/800ff04d31944fdbc8782d910ae7b3792f1d34d9))
* grant CONNECT to the application role and fix the heap size for the AOT cache ([d470322](https://github.com/ahernandez986/control-de-gastos/commit/d470322cec141495d36a9dac29a742bbb31d9cd5))


### Performance

* start faster on Render with a Java AOT cache ([b8ab058](https://github.com/ahernandez986/control-de-gastos/commit/b8ab05845c75e60de995dcae5549bb786f2913d1))


### Documentation

* clarify which run each number comes from and remeasure memory ([5bc558f](https://github.com/ahernandez986/control-de-gastos/commit/5bc558f8727acde704abd01065fc1e5ff16b1348))
* document deployment, database roles and cold start measurements ([0b8d241](https://github.com/ahernandez986/control-de-gastos/commit/0b8d241f61b8cf44a33520159589e60052c25b41))
* record the cold start and deployment results on Render ([70e1fff](https://github.com/ahernandez986/control-de-gastos/commit/70e1fff7f032acc0f9ac628dd8c5fa06e644d99f))
* record the first deployment with separate database roles ([bb535ac](https://github.com/ahernandez986/control-de-gastos/commit/bb535acf154283b6534649ce5e4ab71530cbe338))


### Tests

* require identical JVM options for training and running ([8bed667](https://github.com/ahernandez986/control-de-gastos/commit/8bed667b30fd53dea0f4c5952f932428620a362a))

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
