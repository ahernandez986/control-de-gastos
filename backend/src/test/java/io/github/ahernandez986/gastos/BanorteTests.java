package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;

import com.nimbusds.jose.util.JSONObjectUtils;
import io.github.ahernandez986.gastos.LoginFlow.Phone;
import io.github.ahernandez986.gastos.auth.ExpiredModuleData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;

/** The notifications of Banorte over HTTP. BanorteParserTests covers the texts. All are invented. */
class BanorteTests extends CreditAccountApi {

	private static final String MOMENT = " el 23/Dic/2026 a las 11:10:20";

	private static final String BOUGHT = "Realizaste una COMPRA con tu tarjeta ************4444 en CASA DE TE de $85.00M.N."
			+ MOMENT;

	@Autowired
	java.util.List<ExpiredModuleData> expired;

	private Phone phone;

	private String token;

	private Map<String, Object> account;

	@BeforeEach
	void signInWithAnAccount() throws Exception {
		phone = signIn();
		token = app().captureToken(phone, PERSON);
		account = created(phone, banorte());
	}

	/** Its notification has the ending of the account, and it does not say which card it was. */
	@Test
	void aPurchaseIsRecordedInItsAccountWithoutACard() throws Exception {
		capture("RECORDED", BOUGHT);

		assertThat(transactions(listed(phone, account, ""))).singleElement()
			.satisfies(purchase -> assertThat(purchase).containsEntry("merchant", "CASA DE TE")
				.containsEntry("amount", "85.00")
				.containsEntry("date", "2026-12-23")
				.containsEntry("type", "PURCHASE")
				.doesNotContainKeys("cardId", "category"));
		assertThat(accounts(list(phone)).getFirst()).containsEntry("spent", "85.00");
	}

	@ParameterizedTest
	@ValueSource(strings = { BOUGHT, "Se canceló tu cargo de $5.00", "Compra de $5.00USD en TIENDA" })
	void theNameIsNeverStored(String text, CapturedOutput output) throws Exception {
		capture(text.equals(BOUGHT) ? "RECORDED" : "PENDING", "Hola NOMBRE INVENTADO\n\n" + text);

		assertThat(jdbc.queryForObject("SELECT to_jsonb(e)::text FROM ingestion_events e", String.class))
			.doesNotContain("NOMBRE", "INVENTADO");
		assertThat(jdbc.queryForObject("SELECT text FROM ingestion_events", String.class)).isEqualTo(text);
		assertThat(output.getAll()).doesNotContain("NOMBRE INVENTADO");
	}

	@Test
	void theSamePurchaseIsRecordedOnce() throws Exception {
		capture("RECORDED", BOUGHT);

		capture("RECORDED", BOUGHT);
		capture("RECORDED", BOUGHT.replace(" ", "\n"));
		capture("RECORDED", "Hola NOMBRE INVENTADO\n\n" + BOUGHT);
		assertThat(statuses(4, () -> app().post(LoginFlow.INGESTIONS, body(BOUGHT + "."), token))).containsOnly(200);

		assertThat(count("transactions")).isEqualTo(1);
		assertThat(count("ingestion_events")).isEqualTo(1);
	}

	/** Two equal coffees are told apart by their second. */
	@ParameterizedTest
	@CsvSource({ "11:10:20, 11:10:21", "85.00, 85.01", "CASA DE TE, CASA DE CAFE", "23/Dic, 22/Dic" })
	void anotherPurchaseIsNotAResend(String piece, String other) throws Exception {
		jdbc.update("UPDATE credit_accounts SET starts_on = '2026-12-11'");
		capture("RECORDED", BOUGHT);

		capture("RECORDED", BOUGHT.replace(piece, other));

		assertThat(count("ingestion_events")).isEqualTo(2);
	}

	@Test
	void withoutItsTimeItAlwaysWaits() throws Exception {
		String cut = BOUGHT.replace(MOMENT, " el 23/Dic/2026…");
		capture("PENDING", cut);
		capture("PENDING", cut);

		assertThat(count("ingestion_events WHERE reason = 'MISSING_TIME' AND merchant = 'CASA DE TE' AND amount = 85"
				+ " AND ending = '4444' AND operated_at IS NULL")).isEqualTo(2);
		assertThat(count("transactions")).isZero();
		assertThat(ok(get(phone, LoginFlow.INGESTIONS))).containsEntry("knownAmount", "170.00");
	}

	@Test
	void anotherCurrencyWaits() throws Exception {
		capture("PENDING", BOUGHT.replace("M.N.", "USD"));

		assertThat(reason()).isEqualTo("UNKNOWN_TEXT");
	}

	/** It can be of debit. */
	@Test
	void anEndingThatIsNotRegisteredWaits() throws Exception {
		capture("PENDING", BOUGHT.replace("4444", "9999"));
		assertThat(reason()).isEqualTo("UNKNOWN_CARD");
	}

	/** Only the ending of the account: the one of a card is never in the text. */
	@Test
	void theEndingOfACardOrOfAnotherBankIsNotUsed() throws Exception {
		jdbc.update("UPDATE credit_accounts SET notification_ending = '5555'");
		jdbc.update("""
				INSERT INTO cards (id, user_id, account_id, ending, type, created_at)
				SELECT gen_random_uuid(), user_id, id, '4444', 'PHYSICAL', created_at FROM credit_accounts""");

		capture("PENDING", BOUGHT);

		assertThat(reason()).isEqualTo("UNKNOWN_CARD");
	}

	@Test
	void theAccountInUseIsChosenBetweenTwo() throws Exception {
		Map<String, Object> other = created(phone, banorte());
		capture("PENDING", BOUGHT);
		assertThat(reason()).isEqualTo("SEVERAL_CARDS");

		jdbc.update("UPDATE credit_accounts SET archived = TRUE WHERE id::text = ?", account.get("id"));
		capture("RECORDED", BOUGHT.replace("11:10:20", "11:10:21"));

		assertThat(jdbc.queryForObject("SELECT account_id::text FROM transactions", String.class)).isEqualTo(id(other));
	}

	/** Without its merchant there is less to compare, but the second is still the same. */
	@Test
	void aMerchantThatIsNotAllowedWaitsOnce() throws Exception {
		String numbered = BOUGHT.replace("CASA DE TE", "PAGO 4000 0000 0000 0002");
		capture("PENDING", numbered);

		capture("PENDING", numbered + ".");

		assertThat(reason()).isEqualTo("INVALID_DATA");
		assertThat(count("ingestion_events WHERE merchant IS NULL")).isEqualTo(1);
	}

	@Test
	void afterThirtyDaysTheTextIsGone() throws Exception {
		capture("RECORDED", BOUGHT);
		capture("PENDING", BOUGHT.replace("4444", "9999"));

		transaction.executeWithoutResult(
				status -> expired.forEach(module -> module.purge(NOW.plus(Duration.ofDays(30)), 100)));

		assertThat(count("ingestion_events")).isEqualTo(1);
		assertThat(count("ingestion_events WHERE text IS NULL AND merchant = 'CASA DE TE'")).isEqualTo(1);
	}

	/** Each text goes to the parser of its bank. */
	@Test
	void aTextOfTheOtherBankIsUnknown() throws Exception {
		assertThat(app().post(LoginFlow.INGESTIONS, IngestionTests.body(BOUGHT), token).body()).contains("PENDING");

		assertThat(reason()).isEqualTo("UNKNOWN_TEXT");
	}

	private String reason() {
		return jdbc.queryForObject("SELECT reason FROM ingestion_events WHERE status = 'PENDING'", String.class);
	}

	private static String body(String text) {
		return JSONObjectUtils.toJSONString(Map.of("source", "BANORTE_APP", "body", text));
	}

	private void capture(String result, String text) throws Exception {
		assertThat(app().post(LoginFlow.INGESTIONS, body(text), token).body()).isEqualTo("{\"result\":\"" + result + "\"}");
	}

}
