package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

/** The category that a captured purchase takes from the ones that the person chose. Everything is invented. */
class CategoryByMerchantTests extends CreditAccountApi {

	private static final String STORE = "TIENDA AZUL";

	private Phone phone;

	private String token;

	private Map<String, Object> account;

	private int captured;

	@BeforeEach
	void signInWithACard() throws Exception {
		phone = signIn();
		token = app().captureToken(phone, PERSON);
		account = created(phone, twoCards());
		captured = 0;
	}

	@Test
	void withoutAChoiceItCountsAndHasNoCategory() throws Exception {
		assertThat(capture(STORE)).doesNotContainKey("category");

		assertThat(listed(phone, account, "")).containsEntry("spent", "10.01");
	}

	@Test
	void itTakesTheCategoryChosenInACapturedPurchase() throws Exception {
		edit(capture(STORE), Map.of("category", "RESTAURANTS"));

		assertThat(capture(STORE)).containsEntry("category", "RESTAURANTS");
		assertThat(capture("TIENDA ROJA")).as("another store").doesNotContainKey("category");
	}

	/** The accents, the capitals and the spaces do not matter. */
	@ParameterizedTest
	@ValueSource(strings = { "TIENDA AZUL", "Tiénda  azul" })
	void itTakesTheCategoryOfOneMadeByHand(String merchant) throws Exception {
		buyByHand(merchant, "HEALTH");

		assertThat(capture(STORE)).containsEntry("category", "HEALTH");
	}

	@Test
	void aPurchaseOfBanorteTakesTheOneChosenWithBanamex() throws Exception {
		edit(capture("CASA DE TE"), Map.of("category", "RESTAURANTS"));
		Map<String, Object> banorte = created(phone, banorte());

		HttpResponse<String> response = app().post(LoginFlow.INGESTIONS, JSONObjectUtils.toJSONString(Map.of("source",
				"BANORTE_APP", "body",
				"Realizaste una COMPRA con tu tarjeta ************4444 en CASA DE TE de $85.00M.N. el 23/Dic/2026 a las 11:10:20")),
				token);

		assertThat(response.body()).contains("RECORDED");
		assertThat(transactions(listed(phone, banorte, ""))).singleElement()
			.satisfies(purchase -> assertThat(purchase).containsEntry("category", "RESTAURANTS"));
	}

	/** The last one is the last that the person chose, not the one of the newest purchase. */
	@Test
	void theLastChoiceWinsAlsoInAnOldPurchase() throws Exception {
		Map<String, Object> first = capture(STORE);
		later();
		Map<String, Object> second = capture(STORE);
		edit(second, Map.of("category", "RESTAURANTS"));
		later();
		edit(first, Map.of("category", "GROCERIES"));
		later();

		assertThat(capture(STORE)).containsEntry("category", "GROCERIES");
	}

	@Test
	void aChangeDoesNotTouchTheOtherPurchases() throws Exception {
		Map<String, Object> first = edit(capture(STORE), Map.of("category", "RESTAURANTS"));
		later();
		Map<String, Object> second = capture(STORE);

		edit(second, Map.of("category", "GROCERIES"));

		assertThat(read(first)).isEqualTo(first);
		assertThat(capture(STORE)).containsEntry("category", "GROCERIES");
	}

	/** Without the choice, what was inherited from it teaches nothing. */
	@Test
	void deletingThePurchasesOfTheChoiceForgetsIt() throws Exception {
		Map<String, Object> chosen = edit(capture(STORE), Map.of("category", "RESTAURANTS"));
		Map<String, Object> inherited = capture(STORE);

		assertThat(delete(phone, purchasePath(id(chosen)), 2).statusCode()).isEqualTo(204);

		assertThat(capture(STORE)).doesNotContainKey("category");
		assertThat(read(inherited)).containsEntry("category", "RESTAURANTS");
	}

	/** Whoever has the capture token can send many, and none of them is a choice. */
	@Test
	void anInheritedCategoryIsNotAChoice() throws Exception {
		Map<String, Object> first = edit(capture(STORE), Map.of("category", "RESTAURANTS"));
		later();
		Map<String, Object> inherited = capture(STORE);
		later();
		edit(inherited, Map.of("amount", "99.00"));

		assertThat(jdbc.queryForObject("SELECT category_chosen_at FROM transactions WHERE id = ?", Object.class,
				UUID.fromString(id(inherited))))
			.isNull();
		edit(first, Map.of("category", "GROCERIES"));
		assertThat(capture(STORE)).containsEntry("category", "GROCERIES");
		assertThat(id(first)).isEqualTo(jdbc
			.queryForObject("SELECT id::text FROM transactions WHERE category_chosen_at IS NOT NULL", String.class));
	}

	@Test
	void removingTheCategoryIsAChoice() throws Exception {
		edit(capture(STORE), Map.of("category", "RESTAURANTS"));
		later();

		edit(capture(STORE), Map.of("category", ""));

		assertThat(capture(STORE)).doesNotContainKey("category");
	}

	@Test
	void leavingItEmptyInANewPurchaseIsNotAChoice() throws Exception {
		buyByHand(STORE, "HEALTH");
		later();

		buyByHand(STORE, null);

		assertThat(capture(STORE)).containsEntry("category", "HEALTH");
	}

	/** Before, after and at the same time as the choice. */
	@Test
	void aRenamedPurchaseKeepsItsMerchant() throws Exception {
		Map<String, Object> purchase = edit(capture(STORE), Map.of("merchant", "Comida del lunes"));
		assertThat(capture("COMIDA DEL LUNES")).doesNotContainKey("category");
		purchase = edit(purchase, Map.of("merchant", "Comida", "category", "RESTAURANTS"));
		edit(purchase, Map.of("merchant", "Otra comida"));

		assertThat(capture(STORE)).containsEntry("category", "RESTAURANTS");
		assertThat(capture("OTRA COMIDA")).doesNotContainKey("category");
	}

	/** The bank did not write it, so the person only corrected it. */
	@Test
	void aPurchaseMadeByHandTeachesWithItsNewName() throws Exception {
		Map<String, Object> purchase = buyByHand("TIENDA ASUL", "HEALTH");

		edit(purchase, Map.of("merchant", "Tienda Azul"));

		assertThat(capture(STORE)).containsEntry("category", "HEALTH");
		assertThat(capture("TIENDA ASUL")).doesNotContainKey("category");
	}

	/** The name of the bank, also if the person wrote another one to complete it. */
	@Test
	@SuppressWarnings("unchecked")
	void aCompletedOneTeachesWithTheNameOfTheBank() throws Exception {
		assertThat(send(STORE, "999")).contains("PENDING");
		Map<String, Object> waiting = ((List<Map<String, Object>>) ok(get(phone, LoginFlow.INGESTIONS))
			.get("notifications")).getFirst();
		String body = PendingTests.completed(account.get("id"), cardId(account, 0), "10.00", "Comida", "2026-12-23")
			.replace("\"}}", "\",\"category\":\"RESTAURANTS\"}}");
		assertThat(post(phone, LoginFlow.REVIEW.replace("{ingestionId}", id(waiting)), body).statusCode()).isEqualTo(204);

		assertThat(capture(STORE)).containsEntry("category", "RESTAURANTS");
		assertThat(capture("COMIDA")).doesNotContainKey("category");
	}

	/** The bank did not say a name, so the one of the person is the only one. */
	@Test
	@SuppressWarnings("unchecked")
	void aCompletedOneWithoutTheNameOfTheBankTeachesWithTheOneOfThePerson() throws Exception {
		assertThat(app().post(LoginFlow.INGESTIONS, IngestionTests.body("Cargo raro por $80.00"), token).body())
			.contains("PENDING");
		Map<String, Object> waiting = ((List<Map<String, Object>>) ok(get(phone, LoginFlow.INGESTIONS))
			.get("notifications")).getFirst();
		String body = PendingTests.completed(account.get("id"), cardId(account, 0), "80.00", "Tienda Azul", "2026-12-23")
			.replace("\"}}", "\",\"category\":\"HOME\"}}");
		assertThat(post(phone, LoginFlow.REVIEW.replace("{ingestionId}", id(waiting)), body).statusCode()).isEqualTo(204);

		assertThat(capture(STORE)).containsEntry("category", "HOME");
	}

	/** Only purchases teach, and a cancelled one was also classified by the person. */
	@Test
	void aRefundTeachesNothingAndACancelledPurchaseDoes() throws Exception {
		String refund = JSONObjectUtils.toJSONString(Map.of("requestId", UUID.randomUUID().toString(), "type", "REFUND",
				"accountId", account.get("id"), "cardId", cardId(account, 0), "amount", "5.00", "merchant", STORE, "date",
				"2026-12-23", "category", "TRAVEL"));
		assertThat(post(phone, TransactionTests.TRANSACTIONS, refund).statusCode()).isEqualTo(201);
		Map<String, Object> purchase = capture(STORE);
		assertThat(purchase).doesNotContainKey("category");
		edit(purchase, Map.of("category", "HEALTH"));

		String cancelled = "CANCELADA compra por $ %s con su tarjeta CLASICA BANAMEX 111 en %s el 23/12/2026 11:30:00 AM"
			.formatted(purchase.get("amount"), STORE);
		assertThat(app().post(LoginFlow.INGESTIONS, IngestionTests.body(cancelled), token).body()).contains("RECORDED");
		assertThat(count("transactions WHERE status = 'CANCELLED'")).isEqualTo(1);

		assertThat(capture(STORE)).containsEntry("category", "HEALTH");
	}

	/** Recorded by the previous version, without what the new one adds. */
	@Test
	void anOldPurchaseTeachesWhenItIsEdited() throws Exception {
		Map<String, Object> old = buyByHand(STORE, "HEALTH");
		jdbc.update("UPDATE transactions SET merchant_key = NULL, category_chosen_at = NULL");
		assertThat(capture(STORE)).doesNotContainKey("category");

		edit(old, Map.of("category", "HOME"));

		assertThat(capture(STORE)).containsEntry("category", "HOME");
	}

	/** Another version of the purchase, which is not an edit of its category. */
	@Test
	void theInstallmentsAndTheMoveKeepTheChoice() throws Exception {
		Map<String, Object> bought = capture(STORE);
		// The period of the purchase has to be over.
		clock.stopAt(Instant.parse("2027-01-12T18:00:00Z"));
		phone = signIn();
		Map<String, Object> purchase = edit(bought, Map.of("category", "HOME", "date", "2027-01-08"));

		assertThat(put(phone, purchasePath(id(purchase)) + "/installment-plan", "{\"version\":2,\"months\":3}").statusCode())
			.isEqualTo(200);
		assertThat(put(phone, path(account) + "/periods/1/cutoff", "{\"version\":1,\"cutoff\":\"2027-01-08\"}").statusCode())
			.isEqualTo(200);
		HttpResponse<String> moved = put(phone, purchasePath(id(purchase)) + "/period", "{\"version\":3,\"moved\":true}");
		assertThat(moved.statusCode()).as(moved.body()).isEqualTo(200);

		clock.stopAt(NOW);
		phone = signIn();
		assertThat(capture(STORE)).containsEntry("category", "HOME");
	}

	@Test
	void theDatabaseDoesNotKeepANameOfTheBankWithoutItsKey() throws Exception {
		capture(STORE);

		assertThatThrownBy(() -> jdbc.update("UPDATE transactions SET merchant_key = NULL"))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("transactions_bank_has_merchant_key");
	}

	private void later() {
		clock.stopAt(clock.instant().plusSeconds(1));
	}

	private Map<String, Object> buyByHand(String merchant, String category) throws Exception {
		Map<String, Object> body = new HashMap<>(Map.of("requestId", UUID.randomUUID().toString(), "accountId",
				account.get("id"), "cardId", cardId(account, 0), "amount", "20.00", "merchant", merchant, "date", "2026-12-23"));
		if (category != null) {
			body.put("category", category);
		}
		HttpResponse<String> response = post(phone, TransactionTests.TRANSACTIONS, JSONObjectUtils.toJSONString(body));
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return JSONObjectUtils.parse(response.body());
	}

	/** Each one with its own amount, 10.01 and up, to find it. */
	private Map<String, Object> capture(String merchant) throws Exception {
		assertThat(send(merchant, "111")).contains("RECORDED");
		String amount = "10.%02d".formatted(captured);
		return transactions(listed(phone, account, "")).stream()
			.filter(purchase -> purchase.get("amount").equals(amount))
			.findFirst()
			.orElseThrow();
	}

	private String send(String merchant, String ending) throws Exception {
		captured++;
		String text = IngestionTests.purchase(merchant, ending, "10.%02d".formatted(captured), "23/12/26",
				"7770%02d".formatted(captured));
		return app().post(LoginFlow.INGESTIONS, IngestionTests.body(text), token).body();
	}

	private Map<String, Object> read(Map<String, Object> purchase) throws Exception {
		return transaction(ok(get(phone, purchasePath(id(purchase)))));
	}

	/** As the app sends it: everything that it had, with the changes. An empty category removes it. */
	private Map<String, Object> edit(Map<String, Object> purchase, Map<String, String> changes) throws Exception {
		Map<String, Object> body = new HashMap<>();
		for (String field : List.of("version", "accountId", "cardId", "amount", "merchant", "date", "category")) {
			if (purchase.containsKey(field)) {
				body.put(field, purchase.get(field));
			}
		}
		body.putAll(changes);
		body.remove("category", "");
		return transaction(ok(put(phone, purchasePath(id(purchase)), JSONObjectUtils.toJSONString(body))));
	}

}
