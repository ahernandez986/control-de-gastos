package io.github.ahernandez986.gastos.ingestion.domain;

import static org.assertj.core.api.Assertions.assertThat;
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
class BanorteParserTests {

	static final String PURCHASE = "Realizaste una COMPRA con tu tarjeta ************4444 en CASA DE TE de $85.00M.N. el 06/Ene/2027 a las 09:05:00";

	private static final String GREETED = """
			Hola NOMBRE INVENTADO

			Realizaste una COMPRA con tu tarjeta
			************4444 en FARMACIA LUNA de
			$1,120.50M.N. el 05/Ene/2027 a las 13:10:20""";

	private final BanorteParser parser = new BanorteParser();

	@Test
	void thePurchasesOfTheSpecificationAreRead() {
		assertThat(read(GREETED)).isEqualTo(purchase("FARMACIA LUNA", "1120.50", "2027-01-05T13:10:20"));
		assertThat(read(PURCHASE)).isEqualTo(purchase("CASA DE TE", "85.00", "2027-01-06T09:05:00"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "CAFE DE OLLA DE LA ABUELA", "TIENDA de ropa de niños", "PAGO en linea", "OXXO 12 de $5", "3B" })
	void theMerchantCanHaveTheWordsOfTheText(String merchant) {
		assertThat(read(PURCHASE.replace("CASA DE TE", merchant))).isEqualTo(purchase(merchant, "85.00", "2027-01-06T09:05:00"));
	}

	@ParameterizedTest
	@CsvSource({ "Ene, 01", "Feb, 02", "Mar, 03", "Abr, 04", "May, 05", "Jun, 06", "Jul, 07", "Ago, 08", "Sep, 09", "Oct, 10",
			"Nov, 11", "Dic, 12", "DIC, 12", "ene, 01" })
	void everyMonthIsRead(String month, String number) {
		assertThat(notice(PURCHASE.replace("Ene", month)).operatedAt()).isEqualTo("2027-" + number + "-06T09:05:00");
	}

	/** Shortcuts could send the spaces in another way. */
	@Test
	void theSpacesCanChange() {
		PurchaseNotice expected = notice(PURCHASE);

		assertThat(notice(PURCHASE.replace(" ", "\u00a0"))).isEqualTo(expected);
		assertThat(notice(PURCHASE.replace(" ", "\r\n"))).isEqualTo(expected);
		assertThat(notice(PURCHASE.replace("$85.00M.N.", "$ 85.00 M.N."))).isEqualTo(expected);
		assertThat(notice(PURCHASE + ".")).isEqualTo(expected);
	}

	/** iOS can cut a long text. What came before is known, and the moment is not. */
	@ParameterizedTest
	@ValueSource(strings = { "", " ", "…", "...", " e", " el", " el 06/E…", " el 06/Ene/2027", " el 06/Ene/2027…",
			" el 06/Ene/2027 a", " el 06/Ene/2027 a las", " el 06/Ene/2027 a las 09:05", " el 06/Ene/2027 a las 09:05:0…" })
	void withoutItsTimeTheRestIsKnown(String cut) {
		String text = PURCHASE.replace(" el 06/Ene/2027 a las 09:05:00", cut);

		assertThat(read(text)).isEqualTo(purchase("CASA DE TE", "85.00", null));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			$85.00M.N.          | $85.00USD
			$85.00M.N.          | USD 85.00
			$85.00M.N.          | $85.00
			$85.00M.N.          | $0.00M.N.
			$85.00M.N.          | $10,000,000.00M.N.
			$85.00M.N.          | $8,5.00M.N.
			$85.00M.N.          | $85M.N.
			06/Ene/2027         | 31/Feb/2027
			06/Ene/2027         | 06/Jan/2027
			06/Ene/2027         | 06/Ene/2027 fue rechazada
			a las 09:05:00      | a las 24:05:00
			a las 09:05:00      | a las 09:05:00 y otro texto
			a las 09:05:00      | fue cancelada
			************4444    | ************444
			************4444    | ************44444
			************4444    | 4444
			CASA DE TE          | *
			COMPRA              | DEVOLUCION
			Realizaste          | No realizaste
			""")
	void aTextWithADoubtfulPieceIsUnknown(String piece, String other) {
		assertThat(PURCHASE).contains(piece);
		assertThat(read(PURCHASE.replace(piece, other))).isEqualTo(new Reading.Unknown());
	}

	/** The longest texts that almost match. */
	@ParameterizedTest
	@ValueSource(strings = { " ", "a ", " de $1.00M.N.", " de ", "1,111", "Hola ", "HOLA ", "A ", "\n", "A\n", "de la " })
	void noTextTakesLong(String repeated) {
		for (String start : new String[] { PURCHASE.substring(0, 53), PURCHASE + " ", "Hola ", "Hola A", "" }) {
			String text = (start + repeated.repeat(1000)).substring(0, NotificationText.MAX_LENGTH);
			assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
				read(text);
			});
		}
	}

	@Test
	void nothingPrivateIsPrinted() {
		assertThat(read(PURCHASE).toString()).doesNotContain("CASA", "85", "4444");
	}

	// The name of the person.

	@ParameterizedTest
	@ValueSource(strings = { "Hola NOMBRE INVENTADO\n\n", "Hola NOMBRE INVENTADO\n", "Hola NOMBRE INVENTADO\r\n\r\n",
			"Hola NOMBRE INVENTADO ", "HOLA, Nombre de la Inventada: ", "¡Hola Nombre Inventado! ", "\n hola nombre inventado\n",
			"Hola NOMBRE SEGUNDO\nINVENTADO LARGO\n\n", "Hola\u00a0NOMBRE INVENTADO ", "Hola\nNOMBRE INVENTADO\n\n",
			"Hola\n\nNOMBRE INVENTADO\n\n", "Hola\nNOMBRE INVENTADO\n", "Hola NOMBRE SEGUNDO\nINVENTADO LARGO\n",
			"Hola\nNOMBRE INVENTADO ", "¡Hola! NOMBRE INVENTADO ", "Hola. NOMBRE de la INVENTADA\n",
			"Hola NOMBRE INVENTADO\u2028", "Hola " })
	void theGreetingIsRemoved(String greeting) {
		assertThat(new NotificationText(greeting + PURCHASE).value()).isEqualTo(PURCHASE);
		assertThat(new NotificationText(greeting + "Se canceló tu cargo de $5.00").value())
			.satisfies(text -> assertThat(text).endsWith("cargo de $5.00").doesNotContainIgnoringCase("nombre", "inventad"));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			Hola NOMBRE INVENTADO Se canceló tu compra de $5.00    | Se canceló tu compra de $5.00
			Hola ÁNGEL O'NOMBRE-DOS, tu compra de $5.00 no pasó    | tu compra de $5.00 no pasó
			Hola Nombre Inventado compraste por $5.00              | compraste por $5.00
			Hola NOMBRE de la INVENTADA compraste por $5.00        | compraste por $5.00
			¡Hola! NOMBRE INVENTADO la compra de $5.00 no pasó     | la compra de $5.00 no pasó
			Hola NOMBRE compraste por $5.00 en TIENDA ROJA         | compraste por $5.00 en TIENDA ROJA
			Hola, tenemos $5,000 para ti                           | tenemos $5,000 para ti
			Holanda Tours te cobró $5.00                           | Holanda Tours te cobró $5.00
			""")
	void onlyTheNameIsRemovedFromASingleLine(String text, String left) {
		assertThat(new NotificationText(text).value()).isEqualTo(left);
	}

	@Test
	void whatComesAfterTheLineOfTheNameStays() {
		assertThat(new NotificationText("Hola NOMBRE\nTu compra se canceló\n\nFue de $5.00").value())
			.isEqualTo("Tu compra se canceló\n\nFue de $5.00");
		assertThat(new NotificationText("Hola NOMBRE compraste $5.00\nen TIENDA").value())
			.isEqualTo("compraste $5.00\nen TIENDA");
	}

	@Test
	void theMomentOfBanorteIsFound() {
		assertThat(new NotificationText(PURCHASE).hasMoment()).isTrue();
		assertThat(new NotificationText(GREETED).hasMoment()).isTrue();
		assertThat(new NotificationText(PURCHASE.replace(" a las 09:05:00", "")).hasMoment()).isFalse();
	}

	private static Reading purchase(String merchant, String amount, String operatedAt) {
		return new Reading.Purchase(new PurchaseNotice(Type.PURCHASE, "4444", merchant, new BigDecimal(amount),
				operatedAt == null ? null : LocalDateTime.parse(operatedAt), null, false));
	}

	private Reading read(String text) {
		return parser.read(new NotificationText(text));
	}

	private PurchaseNotice notice(String text) {
		assertThat(read(text)).isInstanceOf(Reading.Purchase.class);
		return ((Reading.Purchase) read(text)).notice();
	}

}
