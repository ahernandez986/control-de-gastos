package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases.CancelledPurchase;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases.Cancellation;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases.Obstacle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/** The purchases that Banamex cancels, and what is left of them. Everything is invented. */
class CancellationTests extends CreditAccountApi {

	private static final String BOUGHT = IngestionTests.purchase("TIENDA AZUL            CIU -", "111", "150.00",
			"23/12/26", "012345");

	private static final String CANCELLED = "CANCELADA compra por $ 150.00 con su tarjeta CLASICA BANAMEX 111 en TIENDA AZUL el 23/12/2026 11:30:00 AM";

	private static final String PROBLEM = "/problems/purchase-cancelled";

	@Autowired
	CapturedPurchases purchases;

	private Phone phone;

	private String token;

	private Map<String, Object> account;

	@BeforeEach
	void signInWithACard() throws Exception {
		phone = signIn();
		token = app().captureToken(phone, PERSON);
		account = created(phone, twoCards());
	}

	@Test
	void theOnlyPurchaseThatMatchesIsCancelled() throws Exception {
		capture("RECORDED", BOUGHT);
		buy(phone, account, 1, "20.00", "2026-12-23", "TRAVEL");

		capture("RECORDED", CANCELLED);

		assertTotal("20.00");
		Map<String, Object> list = listed(phone, account, "");
		// It is still in the list, so it counts.
		assertThat(list).containsEntry("count", 2L).containsEntry("total", "20.00");
		Map<String, Object> cancelled = ofTheStore(list);
		assertThat(cancelled).containsEntry("status", "CANCELLED")
			.containsEntry("amount", "150.00")
			.containsEntry("merchant", "TIENDA AZUL")
			.containsEntry("version", 2L);
		assertThat(transactions(list)).extracting(one -> one.get("status")).containsOnlyOnce("CONFIRMED", "CANCELLED");
		assertThat(ok(get(phone, purchasePath(id(cancelled))))).containsEntry("transaction", cancelled)
			.containsEntry("changes", List.of())
			.doesNotContainKeys("refundable", "move", "installmentOptions", "installmentProgress");
		assertThat(jdbc.queryForMap("SELECT status, type, transaction_id::text FROM ingestion_events WHERE text LIKE 'CANC%'"))
			.containsEntry("status", "RECORDED")
			.containsEntry("type", "CANCELLATION")
			.containsEntry("transaction_id", id(cancelled));
		assertThat(pending()).containsEntry("count", 0L);
	}

	/** In the open period and in the ones to come. */
	@Test
	void itsInstallmentsLeaveEveryTotal() throws Exception {
		capture("RECORDED", BOUGHT);
		buy(phone, account, 1, "20.00", "2026-12-23", null);
		jdbc.update("UPDATE transactions SET installments = 3 WHERE amount = 150");
		assertTotal("70.00");

		capture("RECORDED", CANCELLED);

		assertTotal("20.00");
		assertThat(summary()).doesNotContainKey("installments");
		assertThat(ofTheStore(listed(phone, account, ""))).doesNotContainKey("counted")
			.containsEntry("installments", 3L);
		clock.stopAt(Instant.parse("2027-01-20T18:00:00Z"));
		phone = signIn();
		assertTotal("0.00");
		assertThat(listed(phone, account, "")).containsEntry("earlierInstallments", List.of());
		assertThat(listed(phone, account, "&period=1")).containsEntry("spent", "20.00");
		assertThat(summary().get("pendingPayments").toString()).contains("20.00").doesNotContain("70.00");
	}

	/** Near the cutoff the app offers to move the purchases. This one would change nothing. */
	@Test
	void itIsNotAmongTheOnesNearTheCutoff() throws Exception {
		clock.stopAt(Instant.parse("2027-01-08T18:00:00Z"));
		phone = signIn();
		capture("RECORDED", BOUGHT.replace("23/12/26", "08/01/27"));
		assertThat(near()).containsEntry("count", 1L);

		capture("RECORDED", CANCELLED.replace("23/12/2026", "08/01/2027"));

		assertThat(near()).containsEntry("count", 0L);
	}

	/** The person could no longer take it back, and it would block the cutoff. */
	@Test
	void oneMovedByHandGoesBackToItsPeriod() throws Exception {
		capture("RECORDED", BOUGHT);
		jdbc.update("UPDATE transactions SET moved_to_period = 2");

		capture("RECORDED", CANCELLED);

		assertThat(transactions(listed(phone, account, "")).getFirst()).containsEntry("movedByHand", false)
			.containsEntry("periodNumber", 1L);
	}

	@ParameterizedTest
	@ValueSource(strings = { "CLASICA BANAMEX ADICIONAL 111", "CLASICA BANAMEX111" })
	void theCardCanBeWrittenInAnotherWay(String card) throws Exception {
		capture("RECORDED", BOUGHT);

		capture("RECORDED", CANCELLED.replace("CLASICA BANAMEX 111", card));

		assertTotal("0.00");
	}

	/** Also one recorded by hand, whatever its accents and capitals. */
	@ParameterizedTest
	@ValueSource(strings = { "TIENDA AZUL", "Tienda  Azul", "tiénda azul" })
	void aPurchaseMadeByHandIsAlsoCancelled(String merchant) throws Exception {
		buy(phone, account, 0, "150.00", "2026-12-20", null);
		jdbc.update("UPDATE transactions SET merchant = ?", merchant);

		capture("RECORDED", CANCELLED);

		assertTotal("0.00");
	}

	@Test
	void aRenamedPurchaseIsFoundByTheNameOfTheBank() throws Exception {
		capture("RECORDED", BOUGHT);
		jdbc.update("UPDATE transactions SET merchant = 'Regalo'");

		capture("RECORDED", CANCELLED);

		assertTotal("0.00");
	}

	/** The purchase has its card, also if the person no longer uses it or archived the account. */
	@Test
	void anInactiveCardOrAnArchivedAccountDoNotStopIt() throws Exception {
		capture("RECORDED", BOUGHT);
		jdbc.update("UPDATE cards SET active = FALSE");
		jdbc.update("UPDATE credit_accounts SET archived = TRUE");

		capture("RECORDED", CANCELLED);

		assertThat(count("transactions WHERE status = 'CANCELLED'")).isEqualTo(1);
	}

	@ParameterizedTest
	@CsvSource({ "150.00, 150.01", "BANAMEX 111, BANAMEX 222", "TIENDA AZUL, TIENDA ROJA", "23/12/2026, 22/12/2026" })
	void anotherCancellationWaits(String piece, String other) throws Exception {
		capture("RECORDED", BOUGHT);

		capture("PENDING", CANCELLED.replace(piece, other));

		assertThat(reason()).isEqualTo("PURCHASE_NOT_FOUND");
		assertTotal("150.00");
	}

	@ParameterizedTest
	@CsvSource({ "2026-12-12, RECORDED", "2026-12-11, PENDING" })
	void onlyThePurchasesOfThirtyDaysAreFound(String date, String result) throws Exception {
		buy(phone, account, 0, "150.00", date, null);
		jdbc.update("UPDATE transactions SET merchant = 'TIENDA AZUL'");
		clock.stopAt(Instant.parse("2027-01-11T18:00:00Z"));
		phone = signIn();

		capture(result, CANCELLED.replace("23/12/2026", "11/01/2027"));
	}

	/** The date comes in the text, so a false one must not reach a period that ended long ago. */
	@ParameterizedTest
	@CsvSource({ "2026-12-22T18:00:00Z, PENDING", "2026-12-30T18:00:00Z, RECORDED", "2026-12-31T18:00:00Z, PENDING" })
	void aCancellationOfAnotherTimeWaits(String now, String result) throws Exception {
		capture("RECORDED", BOUGHT);
		clock.stopAt(Instant.parse(now));
		phone = signIn();

		capture(result, CANCELLED);

		if (result.equals("PENDING")) {
			assertThat(reason()).isEqualTo("DATE_OUT_OF_RANGE");
		}
	}

	/** The purchase that comes later is recorded, and the person decides with both in view. */
	@Test
	void aCancellationThatArrivesFirstWaits() throws Exception {
		capture("PENDING", CANCELLED);

		capture("RECORDED", BOUGHT);

		assertThat(reason()).isEqualTo("PURCHASE_NOT_FOUND");
		assertTotal("150.00");
	}

	@Test
	void withSeveralNothingIsCancelled() throws Exception {
		capture("RECORDED", BOUGHT);
		capture("RECORDED", BOUGHT.replace("012345", "012346"));

		capture("PENDING", CANCELLED);

		assertThat(reason()).isEqualTo("SEVERAL_PURCHASES");
		assertTotal("300.00");
	}

	/** Even with the cards of the purchase, which nobody else can have today. */
	@Test
	void thePurchaseOfAnotherUserIsNeverFound() throws Exception {
		capture("RECORDED", BOUGHT);
		CancelledPurchase purchase = new CancelledPurchase(Set.of(UUID.fromString(cardId(account, 0))),
				LocalDate.parse("2026-12-23"), new BigDecimal("150.00"), "TIENDA AZUL", Map.of());

		Cancellation ofAnother = transaction.execute(status -> purchases.cancel(UUID.randomUUID(), purchase));

		assertThat(ofAnother).isEqualTo(new Cancellation(null, Obstacle.NOT_FOUND));
		assertTotal("150.00");
	}

	/** Without the purchase, its refund would leave a balance in favor. */
	@Test
	void aPurchaseWithRefundsIsNotCancelled() throws Exception {
		capture("RECORDED", BOUGHT);
		refund("50.00", 201);

		capture("PENDING", CANCELLED);

		assertThat(reason()).isEqualTo("PURCHASE_WITH_REFUNDS");
		assertTotal("100.00");
	}

	@Test
	void aCardThatIsNotRegisteredWaits() throws Exception {
		capture("PENDING", CANCELLED.replace("111", "999"));

		assertThat(reason()).isEqualTo("UNKNOWN_CARD");
	}

	/** It is not spending, so it does not add to what waits. */
	@Test
	@SuppressWarnings("unchecked")
	void aPendingCancellationIsCompletedAsARefund() throws Exception {
		capture("PENDING", CANCELLED);
		Map<String, Object> list = pending();
		assertThat(list).containsEntry("count", 1L).containsEntry("withoutAmount", 0L).containsEntry("knownAmount", "0.00");
		Map<String, Object> item = ((List<Map<String, Object>>) list.get("notifications")).getFirst();
		assertThat(item).containsEntry("type", "REFUND")
			.containsEntry("amount", "150.00")
			.containsEntry("merchant", "TIENDA AZUL")
			.containsEntry("ending", "111");

		assertThat(post(phone, LoginFlow.REVIEW.replace("{ingestionId}", id(item)),
				PendingTests.completed(account.get("id"), cardId(account, 0), "150.00", "TIENDA AZUL", "2026-12-23")
					.replace("\"accountId\"", "\"type\":\"REFUND\",\"accountId\""))
			.statusCode()).isEqualTo(204);

		assertTotal("-150.00");
	}

	// Resends.

	@Test
	void aResendChangesNothing() throws Exception {
		capture("RECORDED", BOUGHT);
		capture("RECORDED", CANCELLED);

		capture("RECORDED", CANCELLED);
		capture("RECORDED", CANCELLED.replace(" con su", "  con su"));
		capture("RECORDED", BOUGHT);

		assertThat(count("ingestion_events")).isEqualTo(2);
		assertThat(count("transactions")).isEqualTo(1);
		assertTotal("0.00");
	}

	/** The same store, card and amount, bought again. The cancellation that arrives twice is of the first one. */
	@Test
	void aResendDoesNotCancelThePurchaseThatFollowed() throws Exception {
		capture("RECORDED", BOUGHT);
		capture("RECORDED", CANCELLED);
		capture("RECORDED", BOUGHT.replace("012345", "012346"));

		capture("RECORDED", CANCELLED.replace(" con su", "  con su"));
		assertTotal("150.00");

		capture("RECORDED", CANCELLED.replace("11:30:00", "11:30:01"));
		assertTotal("0.00");
	}

	@Test
	void theSameCancellationAtTheSameTimeIsReadOnce() throws Exception {
		capture("RECORDED", BOUGHT);

		assertThat(statuses(6, () -> send(CANCELLED))).containsOnly(200);

		assertThat(count("ingestion_events")).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT version FROM transactions", Integer.class)).isEqualTo(2);
	}

	// Afterwards.

	@Test
	void aCancelledPurchaseCanOnlyBeDeleted() throws Exception {
		capture("RECORDED", BOUGHT);
		String path = purchasePath(jdbc.queryForObject("SELECT id FROM transactions", UUID.class));
		String edit = JSONObjectUtils.toJSONString(Map.of("version", 2, "accountId", account.get("id"), "cardId",
				cardId(account, 0), "amount", "10.00", "merchant", "Otra", "date", "2026-12-23"));
		capture("RECORDED", CANCELLED);

		assertProblem(put(phone, path, edit.replace("\"version\":2", "\"version\":1")), 409, "/problems/transaction-changed");
		assertProblem(put(phone, path, edit), 409, PROBLEM);
		assertProblem(put(phone, path + "/period", "{\"version\":2,\"moved\":true}"), 409, PROBLEM);
		assertProblem(put(phone, path + "/installment-plan", "{\"version\":2,\"months\":3}"), 409, PROBLEM);
		assertProblem(delete(phone, path + "/installment-plan", 2), 409, PROBLEM);
		refund("10.00", 409);
		assertThat(jdbc.queryForObject("SELECT version FROM transactions", Integer.class)).isEqualTo(2);

		assertThat(delete(phone, path, 2).statusCode()).isEqualTo(204);
		assertThat(count("transactions")).isZero();
	}

	@Test
	void theDatabaseDoesNotCancelARefundNorReadTheSameCancellationTwice() throws Exception {
		capture("RECORDED", BOUGHT);
		refund("50.00", 201);
		assertThatThrownBy(() -> jdbc.update("UPDATE transactions SET status = 'CANCELLED'"))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("transactions_only_purchases_cancelled");
		capture("PENDING", CANCELLED);

		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO ingestion_events (id, user_id, source, type, status, reason, text, ending, merchant, amount,
				                              operated_at, created_at)
				SELECT gen_random_uuid(), user_id, source, type, status, reason, text, ending, merchant, amount,
				       operated_at, created_at FROM ingestion_events WHERE type = 'CANCELLATION'"""))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("ingestion_events_same_moment_idx");
	}

	/** With every sum the same in the three places that show it. */
	private void assertTotal(String spent) throws Exception {
		assertThat(listed(phone, account, "")).containsEntry("spent", spent);
		assertThat(summary()).containsEntry("spent", spent);
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", spent);
	}

	private Map<String, Object> summary() throws Exception {
		return ok(get(phone, path(account) + "/summary"));
	}

	private static Map<String, Object> ofTheStore(Map<String, Object> list) {
		return transactions(list).stream().filter(one -> one.get("merchant").equals("TIENDA AZUL")).findFirst().orElseThrow();
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> near() throws Exception {
		return (Map<String, Object>) summary().get("nearCutoff");
	}

	private Map<String, Object> pending() throws Exception {
		return ok(get(phone, LoginFlow.INGESTIONS));
	}

	private void refund(String amount, int status) throws Exception {
		UUID purchase = jdbc.queryForObject("SELECT id FROM transactions WHERE type = 'PURCHASE'", UUID.class);
		HttpResponse<String> response = post(phone, TransactionTests.TRANSACTIONS,
				RefundTests.refund(purchase, account.get("id"), cardId(account, 0), amount, "2026-12-23"));
		if (status == 409) {
			assertProblem(response, 409, PROBLEM);
		}
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
	}

	private String reason() {
		return jdbc.queryForObject("SELECT reason FROM ingestion_events WHERE status = 'PENDING'", String.class);
	}

	private void capture(String result, String text) throws Exception {
		assertThat(send(text).body()).isEqualTo("{\"result\":\"" + result + "\"}");
	}

	private HttpResponse<String> send(String text) throws Exception {
		return app().post(LoginFlow.INGESTIONS, IngestionTests.body(text), token);
	}

}
