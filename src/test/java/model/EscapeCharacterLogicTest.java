/**
 * EscapeCharacterLogicTest.java
 * EscapeCharacterLogic（HTML特殊文字のエスケープ）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EscapeCharacterLogicTest {

	private final EscapeCharacterLogic logic = new EscapeCharacterLogic();

	@Test
	@DisplayName("& < > \" ' の5文字をエスケープする")
	void escapeSpecialCharacters() {
		assertEquals("&amp;&lt;&gt;&quot;&#39;", logic.execute("&<>\"'"));
	}

	@Test
	@DisplayName("& を最初に置き換えるので、二重にエスケープされない")
	void noDoubleEscape() {
		assertEquals("&lt;script&gt;", logic.execute("<script>"));
	}

	@Test
	@DisplayName("特殊文字が無い文字列は、そのまま返す")
	void plainText() {
		assertEquals("Passw0rd!", logic.execute("Passw0rd!"));
	}

	@Test
	@DisplayName("null は空文字にする")
	void nullBecomesEmpty() {
		assertEquals("", logic.execute(null));
	}
}
