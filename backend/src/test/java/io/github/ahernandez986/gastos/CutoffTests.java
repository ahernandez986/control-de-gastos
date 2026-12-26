package io.github.ahernandez986.gastos;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.dao.DataIntegrityViolationException;

import static io.github.ahernandez986.gastos.TransactionTests.MERCHANT;
import static io.github.ahernandez986.gastos.TransactionTests.TRANSACTIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Confirming cutoffs and moving purchases over HTTP, with a real database. The account starts on 11 December
 * and its cutoffs are estimated on 8 January and 10 February, which are Friday and Wednesday. Today is
 * Monday 15 February, so the third period is open.
 */
class CutoffTests extends CreditAccountApi {

	private static final Instant LATER = Instant.parse("2027-02-15T18:00:00Z");

	private Phone phone;

	private Map<String, Object> account;

	@BeforeEach
	void anAccountWithTwoClosedPeriods() throws Exception {
		account = created(signIn(), twoCards());
		clock.stopAt(LATER);
		phone = signIn();
	}

	// The cutoff.

	@Test
	void aConfirmedCutoffMovesThePurchasesBetweenTheEstimateAndTheRealOne() throws Exception {
		Map<String, Object> before = buy(phone, account, 0, "1.00", "2027-01-07", null);
		Map<String, Object> between = buy(phone, account, 0, "2.00", "2027-01-08", null);
		Map<String, Object> after = buy(phone, account, 0, "4.00", "2027-01-09", null);

		Map<String, Object> earlier = ok(confirm(1, 1, "2027-01-07"));

		assertThat(earlier).containsEntry("changedCount", 1L).containsEntry("movedByHand", List.of());
		assertThat(earlier.get("period")).isEqualTo(Map.of("number", 1L, "start", "2026-12-11", "cutoff", "2027-01-07",
				"confirmed", true, "open", false));
		assertThat(changed(earlier)).containsExactly(Map.of(id(between), "1 -> 2"));
		assertPeriods(Map.of(1, List.of(id(before)), 2, List.of(id(after), id(between))));

		Map<String, Object> later = ok(confirm(1, 2, "2027-01-09"));

		assertThat(changed(later)).containsExactly(Map.of(id(after), "2 -> 1"), Map.of(id(between), "2 -> 1"));
		assertPeriods(Map.of(1, List.of(id(after), id(between), id(before)), 2, List.of()));

		Map<String, Object> estimated = ok(remove(1, 3));

		assertThat(estimated.get("period")).isEqualTo(Map.of("number", 1L, "start", "2026-12-11", "cutoff",
				"2027-01-08", "confirmed", false, "open", false));
		assertThat(changed(estimated)).containsExactly(Map.of(id(after), "1 -> 2"));
		assertThat(count("statement_cutoffs")).isZero();
		assertThat(accounts(list(phone)).getFirst()).containsEntry("version", 4L);
	}

	@Test
	void theSameCutoffChangesNothing() throws Exception {
		buy(phone, account, 0, "1.00", "2027-01-08", null);

		assertThat(ok(remove(1, 1))).containsEntry("changedCount", 0L);
		assertThat(accounts(list(phone)).getFirst()).containsEntry("version", 1L);

		// The same day as the estimate is still a confirmation.
		assertThat(ok(confirm(1, 1, "2027-01-08"))).containsEntry("changedCount", 0L);
		assertThat(ok(confirm(1, 2, "2027-01-08"))).containsEntry("changedCount", 0L);
		assertThat(accounts(list(phone)).getFirst()).containsEntry("version", 2L);
		assertThat(count("statement_cutoffs")).isOne();
	}

	@Test
	void aRefundAndThePurchasesOfOtherAccountsStayApart() throws Exception {
		Map<String, Object> purchase = buy(phone, account, 0, "9.00", "2027-01-08", "HEALTH");
		HttpResponse<String> refund = post(phone, TRANSACTIONS,
				RefundTests.refund(id(purchase), account.get("id"), cardId(account, 0), "4.00", "2027-01-08"));
		assertThat(refund.statusCode()).isEqualTo(201);
		Map<String, Object> other = created(phone,
				CreditAccountTests.banamex(UUID.randomUUID(), "2027-02-15"));
		buy(phone, other, 0, "100.00", "2027-02-15", null);

		Map<String, Object> result = ok(confirm(1, 1, "2027-01-07"));

		assertThat(result).containsEntry("changedCount", 2L);
		assertThat(listed(phone, account, "&period=2")).containsEntry("spent", "5.00");
		assertThat(listed(phone, account, "&period=1")).containsEntry("spent", "0.00");
		assertThat(listed(phone, other, "")).containsEntry("spent", "100.00");
	}

	/** More than one page, but the count has all of them. */
	@Test
	void theAnswerListsAHundredAndCountsAll() throws Exception {
		buy(phone, account, 0, "1.00", "2027-01-08", null);
		jdbc.update("""
				INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, created_at)
				SELECT gen_random_uuid(), user_id, gen_random_uuid(), account_id, card_id, amount, merchant, date, created_at
				FROM transactions, generate_series(1, 100)""");

		Map<String, Object> result = ok(confirm(1, 1, "2027-01-07"));

		assertThat(result).containsEntry("changedCount", 101L);
		assertThat(changed(result)).hasSize(100);
	}

	@ParameterizedTest
	@CsvSource({ "1, 2026-12-10", "1, 2027-02-10", "2, 2027-01-08", "2, 2027-02-15", "2, 2027-02-16",
			"1, -999999999-01-01", "2, +999999999-12-31" })
	void aCutoffOutOfRangeIsRejected(int period, String cutoff) throws Exception {
		assertTimeoutPreemptively(Duration.ofSeconds(5),
				() -> assertProblem(confirm(period, 1, cutoff), 409, "/problems/cutoff-out-of-range"));

		assertThat(count("statement_cutoffs")).isZero();
	}

	@Test
	void theLimitsOfACutoffAreAccepted() throws Exception {
		ok(confirm(1, 1, "2026-12-11"));
		ok(remove(1, 2));
		ok(confirm(2, 3, "2027-02-14"));
	}

	@ParameterizedTest
	@CsvSource({ "0, 404", "-1, 404", "4, 404", "2147483647, 404", "2147483648, 400", "x, 400" })
	void aPeriodThatDoesNotExistIsNotFound(String period, int status) {
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
			assertThat(confirm(period, 1, "2027-01-07").statusCode()).isEqualTo(status);
			assertThat(delete(phone, cutoffPath(period), 1).statusCode()).isEqualTo(status);
		});
	}

	@Test
	void theOpenPeriodCannotBeConfirmed() throws Exception {
		assertProblem(confirm(3, 1, "2027-02-12"), 409, "/problems/period-open");
		assertProblem(remove(3, 1), 409, "/problems/period-open");
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"version\":1}", "{\"cutoff\":\"2027-01-07\"}",
			"{\"version\":1,\"cutoff\":\"98765\"}" })
	void invalidDataIsRejectedWithoutRepeatingIt(String body, CapturedOutput output) throws Exception {
		HttpResponse<String> response = put(phone, cutoffPath(1), body);

		assertProblem(response, 400, null);
		assertThat(response.body() + output).doesNotContain("98765");
	}

	/** Neither overwrites the other, also when they arrive at once. */
	@Test
	void anOldVersionOfTheAccountIsRejected() throws Exception {
		assertThat(inOrder(phone, () -> confirm(1, 1, "2027-01-07"), () -> confirm(1, 1, "2027-01-09")))
			.containsExactly(200, 409);

		assertProblem(remove(1, 1), 409, "/problems/account-changed");
		assertThat(jdbc.queryForObject("SELECT cutoff::text FROM statement_cutoffs", String.class))
			.isEqualTo("2027-01-07");
	}

	@Test
	void editingTheAccountKeepsItsConfirmedCutoffs() throws Exception {
		ok(confirm(1, 1, "2027-01-07"));

		ok(put(phone, path(account), "{\"version\":2,\"alias\":\"Otra\",\"cutoffDay\":20,\"paymentDays\":20}"));

		assertThat(cutoffOf(1)).isEqualTo("2027-01-07");
	}

	/** The estimate of the second one would be next to it otherwise. */
	@Test
	void aConfirmedNeighbourLimitsTheCutoff() throws Exception {
		ok(confirm(2, 1, "2027-02-08"));

		assertProblem(confirm(1, 2, "2027-02-08"), 409, "/problems/cutoff-out-of-range");
	}

	// Moving by hand.

	@Test
	void aPurchaseNearAConfirmedCutoffMovesToTheNextPeriodAndBack() throws Exception {
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-01-08", null);
		buy(phone, account, 0, "4.00", "2027-01-12", null);
		assertThat(ok(get(phone, purchasePath(id(purchase))))).doesNotContainKey("move");
		assertProblem(move(purchase, 1, true), 409, "/problems/not-near-confirmed-cutoff");
		ok(confirm(1, 1, "2027-01-08"));
		assertThat(ok(get(phone, purchasePath(id(purchase))))).containsEntry("move", "NEXT");

		Map<String, Object> moved = ok(move(purchase, 1, true));

		assertThat(moved).containsEntry("move", "BACK").containsEntry("changes", List.of());
		assertThat(transaction(moved)).containsEntry("movedByHand", true)
			.containsEntry("periodNumber", 2L)
			.containsEntry("version", 2L)
			.containsEntry("date", "2027-01-08");
		assertThat(moved.get("period")).extracting("number").isEqualTo(2L);
		assertSpent(1, "0.00");
		assertSpent(2, "6.00");
		assertThat(transactions(listed(phone, account, "&period=2"))).extracting(found -> found.get("movedByHand"))
			.containsExactly(false, true);

		Map<String, Object> back = ok(move(purchase, 2, false));

		assertThat(back).containsEntry("move", "NEXT");
		assertThat(transaction(back)).containsEntry("movedByHand", false).containsEntry("periodNumber", 1L);
		assertSpent(1, "2.00");
		assertSpent(2, "4.00");
	}

	/** The home screen adds up in another query. */
	@Test
	void aPurchaseMovedToTheOpenPeriodCountsInTheAccount() throws Exception {
		Map<String, Object> purchase = buy(phone, account, 1, "2.00", "2027-02-10", "HEALTH");
		buy(phone, account, 0, "4.00", "2027-02-12", null);
		ok(confirm(2, 1, "2027-02-10"));
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "4.00");

		ok(move(purchase, 1, true));

		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "6.00");
		assertThat(listed(phone, account, "")).containsEntry("spent", "6.00");
		assertThat(listed(phone, account, "&category=HEALTH")).containsEntry("total", "2.00").containsEntry("count", 1L);
	}

	/** Friday 8 January, and the two business days before it. */
	@ParameterizedTest
	@CsvSource({ "2027-01-05, false", "2027-01-06, true", "2027-01-08, true", "2027-01-09, false" })
	void onlyTheLastThreeBusinessDaysCanMove(String date, boolean near) throws Exception {
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", date, null);
		ok(confirm(1, 1, "2027-01-08"));

		assertThat(move(purchase, 1, true).statusCode()).isEqualTo(near ? 200 : 409);
	}

	@Test
	void refundsMoveToo() throws Exception {
		HttpResponse<String> refund = post(phone, TRANSACTIONS,
				RefundTests.refund(null, account.get("id"), cardId(account, 0), "4.00", "2027-01-08"));
		ok(confirm(1, 1, "2027-01-08"));

		Map<String, Object> recorded = JSONObjectUtils.parse(refund.body());
		ok(move(recorded, 1, true));

		assertSpent(1, "0.00");
		assertSpent(2, "-4.00");
	}

	@Test
	void movingTwiceOrWithAnOldVersionChangesNothing() throws Exception {
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(confirm(1, 1, "2027-01-08"));

		assertThat(transaction(ok(move(purchase, 1, false)))).containsEntry("version", 1L);
		ok(move(purchase, 1, true));
		assertThat(transaction(ok(move(purchase, 2, true)))).containsEntry("version", 2L)
			.containsEntry("periodNumber", 2L);
		assertProblem(move(purchase, 1, false), 409, "/problems/transaction-changed");
	}

	/** Decided by the owner: it is not an edit. */
	@Test
	void movingDoesNotCountAsAnEdit() throws Exception {
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(confirm(1, 1, "2027-01-08"));

		for (int version = 1; version <= 8; version++) {
			ok(move(purchase, version, version % 2 == 1));
		}

		assertThat(history(ok(edit(purchase, 9, account, "3.00", "2027-01-08")))).hasSize(1);
	}

	@Test
	void aCorrectionKeepsWhatWasMovedByHandAndShowsIt() throws Exception {
		Map<String, Object> moved = buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(confirm(1, 1, "2027-01-08"));
		ok(move(moved, 1, true));

		// Now its date is in the second period too.
		Map<String, Object> corrected = ok(confirm(1, 2, "2027-01-07"));

		assertThat(corrected).containsEntry("changedCount", 0L);
		assertThat(movedByHand(corrected)).singleElement()
			.satisfies(found -> assertThat(found).containsEntry("id", id(moved))
				.containsEntry("periodNumber", 2L)
				.containsEntry("movedByHand", true));
		assertThat(movedByHand(ok(remove(1, 3)))).hasSize(1);
		assertSpent(2, "2.00");
		// Also without a confirmed cutoff it can go back.
		assertThat(transaction(ok(move(moved, 2, false)))).containsEntry("periodNumber", 1L);
	}

	@ParameterizedTest
	@CsvSource({ "2027-01-07, 2.00, false", "2027-01-08, 3.00, true" })
	void onlyAnotherDateTakesItBack(String date, String amount, boolean stays) throws Exception {
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(confirm(1, 1, "2027-01-08"));
		ok(move(purchase, 1, true));

		Map<String, Object> edited = ok(edit(purchase, 2, account, amount, date));

		assertThat(transaction(edited)).containsEntry("movedByHand", stays).containsEntry("periodNumber", stays ? 2L : 1L);
	}

	@Test
	void anotherAccountTakesItBack() throws Exception {
		clock.stopAt(NOW);
		Map<String, Object> other = created(signIn(), banamex());
		clock.stopAt(LATER);
		phone = signIn();
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(confirm(1, 1, "2027-01-08"));
		ok(move(purchase, 1, true));

		Map<String, Object> edited = ok(edit(purchase, 2, other, "2.00", "2027-01-08"));

		assertThat(transaction(edited)).containsEntry("movedByHand", false).containsEntry("periodNumber", 1L);
	}

	/**
	 * The bank closed on 28 December, so its cutoff of January is the second one and the open one is the fourth.
	 * Without it, the open one is the third again.
	 */
	@Test
	void aCorrectionNeverLeavesAPurchaseInAPeriodToCome() throws Exception {
		ok(confirm(1, 1, "2026-12-28"));
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-02-10", null);
		assertThat(purchase).containsEntry("periodNumber", 3L);
		ok(confirm(3, 2, "2027-02-10"));
		ok(move(purchase, 1, true));
		ok(remove(3, 3));

		assertProblem(remove(1, 4), 409, "/problems/moved-to-future-period");

		assertThat(cutoffOf(1)).isEqualTo("2026-12-28");
		ok(move(purchase, 2, false));
		ok(remove(1, 4));
		assertThat(ok(get(phone, purchasePath(id(purchase)))).get("period")).extracting("number").isEqualTo(2L);
	}

	/** Months later the period to come is no longer one, so nothing rejects the change: it must be shown. */
	@Test
	void aCorrectionShowsAPurchaseThatIsNowFarFromTheChosenPeriod() throws Exception {
		clock.stopAt(Instant.parse("2027-04-15T18:00:00Z"));
		phone = signIn();
		ok(confirm(1, 1, "2026-12-28"));
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-02-10", null);
		ok(confirm(3, 2, "2027-02-10"));
		ok(move(purchase, 1, true));
		ok(remove(3, 3));

		Map<String, Object> removed = ok(remove(1, 4));

		assertThat(movedByHand(removed)).singleElement()
			.satisfies(found -> assertThat(found).containsEntry("id", id(purchase)).containsEntry("periodNumber", 4L));
	}

	/** The estimate of the first one is 8 January. */
	@Test
	void aCutoffIsNotRemovedIfItsEstimateCrossesAConfirmedOne() throws Exception {
		ok(confirm(1, 1, "2026-12-28"));
		ok(confirm(2, 2, "2027-01-05"));

		assertProblem(remove(1, 3), 409, "/problems/cutoff-out-of-range");
	}

	@Test
	void aPurchaseOfAnArchivedAccountMoves() throws Exception {
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(put(phone, path(account) + "/archived", "{\"version\":1,\"archived\":true}"));
		ok(confirm(1, 2, "2027-01-08"));

		ok(move(purchase, 1, true));

		assertSpent(2, "2.00");
	}

	/** Its date is before the period, so it goes last, alone in the second page. */
	@Test
	void thePagesIncludeWhatWasMovedByHand() throws Exception {
		buy(phone, account, 0, "1.00", "2027-01-12", null);
		jdbc.update("""
				INSERT INTO transactions (id, user_id, request_id, account_id, card_id, amount, merchant, date, created_at)
				SELECT gen_random_uuid(), user_id, gen_random_uuid(), account_id, card_id, amount, merchant, date, created_at
				FROM transactions, generate_series(1, 99)""");
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(confirm(1, 1, "2027-01-08"));
		ok(move(purchase, 1, true));

		Map<String, Object> first = listed(phone, account, "&period=2");
		Map<String, Object> second = listed(phone, account, "&period=2&cursor=" + first.get("nextCursor"));

		assertThat(first).containsEntry("count", 101L).containsEntry("spent", "102.00");
		assertThat(transactions(second)).extracting(CreditAccountApi::id).containsExactly(id(purchase));
	}

	// With everything else.

	@Test
	void deletingTheUserDeletesTheirCutoffs() throws Exception {
		ok(confirm(1, 1, "2027-01-08"));
		// The invented Google signs in at this time.
		clock.stopAt(NOW);
		phone = signIn();

		assertThat(app().deleteAccount(phone, permission(phone)).statusCode()).isEqualTo(204);

		assertNothingLeft();
	}

	@Test
	void theTokenOfAClosedSessionChangesNothing() throws Exception {
		Map<String, Object> purchase = buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(confirm(1, 1, "2027-01-08"));
		jdbc.update("UPDATE sessions SET revoked_at = started_at, revocation_reason = 'SIGNED_OUT'");

		assertThat(confirm(1, 2, "2027-01-07").statusCode()).isEqualTo(401);
		assertThat(remove(1, 2).statusCode()).isEqualTo(401);
		assertThat(move(purchase, 1, true).statusCode()).isEqualTo(401);

		assertThat(jdbc.queryForObject("SELECT cutoff::text FROM statement_cutoffs", String.class))
			.isEqualTo("2027-01-08");
		assertThat(count("transactions WHERE moved_to_period IS NOT NULL")).isZero();
	}

	/** Whoever arrives second waits, and leaves nothing behind. */
	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void aSimultaneousDeletionOfTheUserLeavesNothing(boolean deletionFirst) throws Exception {
		clock.stopAt(NOW);
		phone = signIn();
		String permission = permission(phone);
		// So that its first period has closed too.
		jdbc.update("UPDATE credit_accounts SET starts_on = '2026-10-15'");
		jdbc.update("UPDATE cutoff_rules SET first_month = '2026-11-01'");
		Callable<HttpResponse<String>> deletion = () -> app().deleteAccount(phone, permission);
		Callable<HttpResponse<String>> confirmation = () -> confirm(1, 1, "2026-11-09");

		assertThat(deletionFirst ? inOrder(phone, deletion, confirmation) : inOrder(phone, confirmation, deletion))
			.isEqualTo(deletionFirst ? List.of(204, 401) : List.of(200, 204));

		assertNothingLeft();
	}

	/** The database rejects what a mistake in the code would let through. */
	@ParameterizedTest
	@ValueSource(strings = { "UPDATE statement_cutoffs SET period = 0",
			"UPDATE statement_cutoffs SET user_id = gen_random_uuid()",
			"INSERT INTO statement_cutoffs SELECT * FROM statement_cutoffs",
			"UPDATE transactions SET moved_to_period = 0" })
	void theDatabaseRejectsInvalidRows(String sql) throws Exception {
		buy(phone, account, 0, "2.00", "2027-01-08", null);
		ok(confirm(1, 1, "2027-01-08"));

		assertThatThrownBy(() -> jdbc.update(sql)).isInstanceOf(DataIntegrityViolationException.class);
	}

	private HttpResponse<String> confirm(Object period, int version, String cutoff) throws Exception {
		return put(phone, cutoffPath(period), "{\"version\":" + version + ",\"cutoff\":\"" + cutoff + "\"}");
	}

	private HttpResponse<String> remove(int period, int version) throws Exception {
		return delete(phone, cutoffPath(period), version);
	}

	private String cutoffPath(Object period) {
		return path(account) + "/periods/" + period + "/cutoff";
	}

	private HttpResponse<String> move(Map<String, Object> transaction, int version, boolean moved) throws Exception {
		return put(phone, purchasePath(id(transaction)) + "/period",
				"{\"version\":" + version + ",\"moved\":" + moved + "}");
	}

	private HttpResponse<String> edit(Map<String, Object> transaction, int version, Map<String, Object> to,
			String amount, String date) throws Exception {
		return put(phone, purchasePath(id(transaction)),
				TransactionEditTests.changes(version, to.get("id"), cardId(to, 0), amount, MERCHANT, date));
	}

	private void assertPeriods(Map<Integer, List<String>> expected) throws Exception {
		for (var period : expected.entrySet()) {
			assertThat(transactions(listed(phone, account, "&period=" + period.getKey()))).as("" + period.getKey())
				.extracting(CreditAccountApi::id)
				.containsExactlyElementsOf(period.getValue());
		}
	}

	private void assertSpent(int period, String spent) throws Exception {
		assertThat(listed(phone, account, "&period=" + period)).containsEntry("spent", spent)
			.containsEntry("total", spent);
	}

	private Object cutoffOf(int period) throws Exception {
		return ((Map<?, ?>) listed(phone, account, "&period=" + period).get("period")).get("cutoff");
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, String>> changed(Map<String, Object> result) {
		return ((List<Map<String, Object>>) result.get("changed")).stream()
			.map(found -> Map.of(id(transaction(found)),
					found.get("previousPeriodNumber") + " -> " + transaction(found).get("periodNumber")))
			.toList();
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> movedByHand(Map<String, Object> result) {
		return (List<Map<String, Object>>) result.get("movedByHand");
	}

}
