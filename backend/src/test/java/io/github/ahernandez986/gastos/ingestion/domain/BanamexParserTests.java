package io.github.ahernandez986.gastos.ingestion.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice.Type;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** With the examples of docs/PROYECTO.md, section 5. All of them are invented. */
class BanamexParserTests {

	private static final String PURCHASE = "Retiro/Compra TIENDA AZUL            CIU - CLASICA BANAMEX ADICIONAL 111 monto $ 150.00 el 05/01/27 01:10:20 PM. Auto. 012345";

	private final BanamexParser parser = new BanamexParser();

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
			Retiro/Compra TIENDA AZUL            CIU - CLASICA BANAMEX ADICIONAL 111 monto $ 150.00 el 05/01/27 01:10:20 PM. Auto. 012345 | 111 | TIENDA AZUL        | 150.00  | 2027-01-05T13:10:20 | 012345
			Retiro/Compra GASOLINERA SOL 1       CUA CLASICA BANAMEX222 monto $1,400.00 el 05/01/27 03:15:30 PM. Auto. 654321              | 222 | GASOLINERA SOL 1   | 1400.00 | 2027-01-05T15:15:30 | 654321
			Retiro/Compra PAGOS *TIENDAROJATep - CLASICA BANAMEX ADICIONAL 111 monto $ 275.50 el 05/01/27 05:20:10 PM. Auto. 112233       | 111 | PAGOS *TIENDAROJA  | 275.50  | 2027-01-05T17:20:10 | 112233
			""")
	void thePurchasesOfTheSpecificationAreRead(String text, String ending, String merchant, BigDecimal amount,
			LocalDateTime operatedAt, String authorization) {
		assertThat(read(text)).isEqualTo(new Reading.Purchase(
				new PurchaseNotice(Type.PURCHASE, ending, merchant, amount, operatedAt, authorization, false)));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"Retiro/Compra Cheques M.N. 333 monto $500.00 el 05/01/27 12:00:00 PM. Auto. 12345",
			"Deposito Cheques M.N. 333 monto $2,000.00 el 05/01/27 11:00:00 AM No. Autorizacion 223344. En operaciones con cheque valida tu saldo antes de realizar cualquier operacion.",
			"Depósito Cheques M.N. 333 monto $ 1.00 el 05/01/27 11:00:00 AM" })
	void checkingAccountsAndDepositsAreNotOfCredit(String text) {
		assertThat(read(text)).isEqualTo(new Reading.NotOfCredit());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			CLASICA BANAMEX 111 en TIENDA AZUL          | TIENDA AZUL
			CLASICA BANAMEX ADICIONAL 111 en TIENDA AZUL | TIENDA AZUL
			CLASICA BANAMEX111 en CAFE en el CENTRO Tep | CAFE en el CENTRO Tep
			CLASICA BANAMEX 111 en CAJERO 12            | CAJERO 12
			""")
	void aCancellationIsRead(String middle, String merchant) {
		assertThat(read("CANCELADA compra por $ 150.00 con su tarjeta " + middle + " el 05/01/2027 02:00:00 PM"))
			.isEqualTo(new Reading.Purchase(new PurchaseNotice(Type.CANCELLATION, "111", merchant,
					new BigDecimal("150.00"), LocalDateTime.parse("2027-01-05T14:00:00"), null, false)));
	}

	/** Only what is recognized with certainty is ignored or recorded. */
	@ParameterizedTest
	@ValueSource(strings = {
			"CANCELADA compra por $ 150.00 con su tarjeta ORO BANAMEX 111 en TIENDA AZUL el 05/01/2027 02:00:00 PM",
			"CANCELADA compra por $ 150.00 con su tarjeta CLASICA BANAMEX 111 en TIENDA AZUL",
			"CANCELADA compra por $ 0.00 con su tarjeta CLASICA BANAMEX 111 en TIENDA AZUL el 05/01/2027 02:00:00 PM",
			"CANCELADA compra por $ 150.00 con su tarjeta CLASICA BANAMEX 111 en TIENDA AZUL el 31/02/2027 02:00:00 PM",
			"Compra RECHAZADA de $150.00", "Retiro/Compra Cheques M.N. 333 monto $500.00",
			"Deposito de $500.00", "Promo: Retiro/Compra Cheques M.N. 333 monto $500.00 el 05/01/27 12:00:00 PM. Auto. 12345",
			"Retiro/Compra TIENDA AZUL CIU - ORO BANAMEX 111 monto $ 150.00 el 05/01/27 01:10:20 PM. Auto. 012345" })
	void anythingElseIsUnknown(String text) {
		assertThat(read(text)).isEqualTo(new Reading.Unknown());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			$ 150.00     | USD 150.00
			$ 150.00     | $ 0.00
			$ 150.00     | $ 10,000,000.00
			$ 150.00     | $ 1,50.00
			$ 150.00     | $ 150
			05/01/27     | 31/02/27
			05/01/27     | 05/13/27
			05/01/27     | 5/1/27
			01:10:20 PM  | 13:10:20 PM
			01:10:20 PM  | 00:10:20 PM
			01:10:20 PM  | 01:10:20
			01:10:20 PM  | 01:10 PM
			Auto. 012345 | Auto.
			Auto. 012345 | Auto. 012345 y otro texto
			L 111        | L 11
			L 111        | L 1111
			TIENDA AZUL            CIU - | -
			""")
	void aPurchaseWithADoubtfulPieceIsUnknown(String piece, String other) {
		assertThat(PURCHASE).contains(piece);
		assertThat(read(PURCHASE.replace(piece, other))).isEqualTo(new Reading.Unknown());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			$ 150.00    | $9,999,999.99 | 9999999.99
			$ 150.00    | $1400.00      | 1400.00
			$ 150.00    | $0.01         | 0.01
			""")
	void amountsAreRead(String piece, String other, BigDecimal amount) {
		assertThat(purchase(PURCHASE.replace(piece, other)).amount()).isEqualByComparingTo(amount);
	}

	@ParameterizedTest
	@CsvSource({ "05/01/2027 01:10:20 PM, 2027-01-05T13:10:20", "05/01/27 12:00:00 AM, 2027-01-05T00:00:00",
			"05/01/27 12:00:00 PM, 2027-01-05T12:00:00", "29/02/28 11:59:59 PM, 2028-02-29T23:59:59" })
	void theMomentIsTheOneOfThePurchase(String text, LocalDateTime moment) {
		assertThat(purchase(PURCHASE.replace("05/01/27 01:10:20 PM", text)).operatedAt()).isEqualTo(moment);
	}

	/** Shortcuts could send the spaces in another way. */
	@Test
	void theSpacesCanChange() {
		PurchaseNotice expected = purchase(PURCHASE);

		assertThat(purchase("  " + PURCHASE.replace(" ", "\u00a0") + "\n")).isEqualTo(expected);
		assertThat(purchase(PURCHASE.replace(" CLASICA", "\nCLASICA"))).isEqualTo(expected);
		assertThat(purchase(PURCHASE.replaceAll(" +", " "))).isEqualTo(expected);
		assertThat(purchase(PURCHASE + ".")).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
			"CAFE UNO      Tep"     | CAFE UNO
			"CAFE UNO UAU"          | CAFE UNO
			"CAFE UNO TEP"          | CAFE UNO
			"CAFE UNOTEP"           | CAFE UNOTEP
			"CAFETep"               | CAFE
			"CAFE Tep"              | CAFE
			"CAFE SOL"              | CAFE SOL
			"CAFE   DEL   SOL"      | CAFE DEL
			"Cafe del Sol"          | Cafe del Sol
			"CAFE   AVENIDA"        | CAFE AVENIDA
			"CIU"                   | CIU
			"CAFE CLASICA BANAMEX 9" | CAFE CLASICA BANAMEX 9
			"CAFE EL NIÑOTep"       | CAFE EL NIÑO
			""")
	void theCityIsRemovedOnlyWhenItCanBeToldApart(String merchant, String clean) {
		assertThat(purchase(PURCHASE.replace("TIENDA AZUL            CIU", merchant)).merchant()).isEqualTo(clean);
	}

	@ParameterizedTest
	@ValueSource(strings = { "CAJERO 123", "CAJEROS UNO", "Cajero automatico", "ATM 55", "RETIRO SUC 4", "DISPOSICIÓN EN LINEA",
			"DISPOSICION", "RETIROEFECTIVO" })
	void cashIsMarked(String merchant) {
		assertThat(purchase(PURCHASE.replace("TIENDA AZUL", merchant)).possibleWithdrawal()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "TIENDA AZUL", "PATMOS", "BATMAN" })
	void aStoreIsNotCash(String merchant) {
		assertThat(purchase(PURCHASE.replace("TIENDA AZUL", merchant)).possibleWithdrawal()).isFalse();
	}

	/** The longest texts that almost match. */
	@ParameterizedTest
	@ValueSource(strings = { " ", "a ", "  -", "CLASICA BANAMEX 111 ", "$1,111", "Cheques " })
	void noTextTakesLong(String repeated) {
		for (String start : new String[] { "Retiro/Compra ", "Retiro/Compra a", "Deposito a",
				"CANCELADA compra por $1.00 con su tarjeta CLASICA BANAMEX 111 en a", "" }) {
			String text = (start + repeated.repeat(1000)).substring(0, NotificationText.MAX_LENGTH);
			assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
				new NotificationText(text).hasAmount();
				assertThat(read(text)).isEqualTo(new Reading.Unknown());
			});
		}
	}

	@Test
	void aLongPaddingIsRead() {
		String text = PURCHASE.replace("AZUL            CIU", "AZUL" + " ".repeat(850) + "CIU");

		assertTimeoutPreemptively(Duration.ofSeconds(1), () -> assertThat(purchase(text).merchant()).isEqualTo("TIENDA AZUL"));
	}

	// The text.

	@ParameterizedTest
	@ValueSource(strings = { "$5", "por $ 1,200", "de 45.50 hoy", "de 45,50", "son 300 pesos", "20 USD", "EUR 20", "20 dólares",
			"85M.N.", "por 1,500 en una tienda", "$\u00a05" })
	void anAmountIsFound(String text) {
		assertThat(new NotificationText(text).hasAmount()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "  ", "Tu código es 123456", "Vence 05/01/27 a las 10:30", "Gana $ hoy", "3 meses", "4 nuevos",
			"Versión 1.234" })
	void aTextWithoutAnAmountHasNone(String text) {
		assertThat(new NotificationText(text).hasAmount()).isFalse();
	}

	@Test
	void theTextLosesOnlyWhatCannotBeStored() {
		assertThat(new NotificationText(" a\u0000b\ud800c\nñ 😀 ").value()).isEqualTo("abc\nñ 😀");
		assertThat(new NotificationText("x".repeat(1000)).value()).hasSize(1000);
	}

	@Test
	void aMissingOrLongTextIsRejectedWithoutRepeatingIt() {
		assertThatThrownBy(() -> new NotificationText(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new NotificationText("privado".repeat(200))).isInstanceOf(IllegalArgumentException.class)
			.hasMessageNotContaining("privado");
	}

	@Test
	void nothingPrivateIsPrinted() {
		Reading reading = read(PURCHASE);

		assertThat(reading + " " + new NotificationText(PURCHASE)).doesNotContain("TIENDA", "150", "111", "012345");
	}

	private Reading read(String text) {
		return parser.read(new NotificationText(text));
	}

	private PurchaseNotice purchase(String text) {
		assertThat(read(text)).isInstanceOf(Reading.Purchase.class);
		return ((Reading.Purchase) read(text)).notice();
	}

}
