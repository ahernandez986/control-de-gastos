package io.github.ahernandez986.gastos.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PrivacyNoticeTextTests {

	private static final Path DOCUMENT = Path.of("../docs/aviso-de-privacidad.md");

	private static final Path SERVED = Path.of("src/main/resources/privacy-notice.md");

	private static final String CONTACT = "contacto_inventado@example.com";

	private static final String TEXT = "# Aviso\n\nVersión 7 · Vigente desde el 1 de enero de 2030\n\n{{correo_de_contacto}}\n";

	/**
	 * The SHA-256 of every version. People accepted these exact words, so never change a line: a new
	 * text needs a new version, and a new line here.
	 */
	private static final Map<String, String> VERSIONS = Map.of( //
			"1", "918586ced240e0e5292ffd36695c6b8a551215a2f0de8418a31732be34038a52", //
			"2", "0b146374b8262d7317a078d5a632ae2326a60e3119c4e1945f17015e8a496ace", //
			"3", "669aff29a2a55a77f9ed32d3e7855626d6070014a4d1308224670ff2bde95095", //
			"4", "eca7f053d5f7450a52be0e4dc34eea816a36a4807657e21eb4af552208cb0bb9");

	@Test
	void theServedTextIsTheDocument() throws Exception {
		assertThat(Files.readString(SERVED)).isEqualTo(Files.readString(DOCUMENT));
	}

	@Test
	void theTextCannotChangeWithoutANewVersion() throws Exception {
		byte[] text = Files.readAllBytes(DOCUMENT);
		String version = PrivacyNotice.parse(Files.readString(DOCUMENT), CONTACT, true).version();

		assertThat(VERSIONS).containsEntry(version,
				HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text)));
	}

	/** Going back to an old text would ask everyone to accept it again. */
	@Test
	void theDocumentIsTheNewestVersion() throws Exception {
		String version = PrivacyNotice.parse(Files.readString(DOCUMENT), CONTACT, true).version();

		assertThat(VERSIONS.keySet().stream().mapToInt(Integer::parseInt).max()).hasValue(Integer.parseInt(version));
	}

	/** The repository is public. */
	@Test
	void theDocumentHoldsNoAddress() throws Exception {
		assertThat(Files.readString(DOCUMENT)).contains("{{correo_de_contacto}}").doesNotContain("@");
	}

	@Test
	void theContactReplacesItsMark() {
		PrivacyNotice notice = PrivacyNotice.parse(TEXT, " " + CONTACT + " ", true);

		assertThat(notice.version()).isEqualTo("7");
		assertThat(notice.content()).isEqualTo(TEXT.replace("{{correo_de_contacto}}", CONTACT));
		assertThat(notice.isCurrent("7")).isTrue();
		assertThat(notice.isCurrent("6")).isFalse();
		assertThat(notice.isCurrent(null)).isFalse();
	}

	@Test
	void onlyALoginThatIsOffWorksWithoutAContact() {
		assertThat(PrivacyNotice.parse(TEXT, "", false).content()).contains("sin configurar").doesNotContain("{{");
		assertThatIllegalStateException().isThrownBy(() -> PrivacyNotice.parse(TEXT, " ", true))
			.withMessageContaining("PRIVACY_CONTACT_EMAIL is missing");
	}

	@ParameterizedTest
	@ValueSource(strings = { "private-text", "a@b", "a@example.com, b@example.com", "[x](https://example.com)@example.com",
			"a@example.com\nb", "a b@example.com" })
	void aWrongContactIsRejectedWithoutRepeatingIt(String contact) {
		assertThatIllegalStateException().isThrownBy(() -> PrivacyNotice.parse(TEXT, contact, false))
			.withMessage("PRIVACY_CONTACT_EMAIL must be one email address");
	}

	@ParameterizedTest
	@ValueSource(strings = { "{{correo_de_contacto}}", "Versión 7 · Vigente desde el 1 de enero de 2030",
			"Versión con espacios · Vigente desde hoy {{correo_de_contacto}}" })
	void aTextWithoutVersionOrContactIsRejected(String text) {
		assertThatIllegalStateException().isThrownBy(() -> PrivacyNotice.parse(text, CONTACT, true))
			.withMessageContaining("needs its version");
	}

}
