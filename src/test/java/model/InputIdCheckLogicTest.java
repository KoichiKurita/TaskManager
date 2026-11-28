/**
 * InputIdCheckLogicTest.java
 * InputIdCheckLogic（ユーザーIDの入力チェック）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InputIdCheckLogicTest {

	private static final String ONLY_ALLOWED = "※ユーザIDは半角英数字と「-」「_」だけで入力してください（空白・ほかの記号・全角文字は使えません）";

	private final InputIdCheckLogic logic = new InputIdCheckLogic();

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "aliceuser", "user0001", "alice-user_01", "a1234567890123456789012345678901234567890123456789" })
	@DisplayName("8〜50文字の半角英数字と - _ は、エラーにならない")
	void valid(String userId) {
		assertEquals(List.of(), logic.execute(userId));
	}

	@Test
	@DisplayName("7文字以下・空文字・null は「8文字以上」のエラーになる")
	void tooShort() {
		assertTrue(logic.execute("user001").contains("※ユーザIDは8文字以上で入力してください"), "7文字");
		assertEquals(List.of("※ユーザIDは8文字以上で入力してください"), logic.execute(""), "空文字");
		assertEquals(List.of("※ユーザIDは8文字以上で入力してください"), logic.execute(null), "null");
	}

	@Test
	@DisplayName("51文字以上は「50文字以下」のエラーになる")
	void tooLong() {
		assertTrue(logic.execute("a".repeat(51)).contains("※ユーザIDは50文字以下で入力してください"));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "aliceユーザー", "aliceゆーざー", "aliceﾕｰｻﾞｰ01" })
	@DisplayName("カタカナ・ひらがな・半角カナを含むと、エラーになる")
	void kana(String userId) {
		assertTrue(logic.execute(userId).contains(ONLY_ALLOWED));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "漢字のユーザー名です", "東京都千代田区丸内", "alice@example", "alice!user", "alice.user01", "ａｌｉｃｅｕｓｅｒ" })
	@DisplayName("漢字・記号（- _ 以外）・全角英数字を含むと、エラーになる（以前は通っていた。#46）")
	void otherCharacters(String userId) {
		assertTrue(logic.execute(userId).contains(ONLY_ALLOWED));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "alice user", "alice\tuser", "alice　user", "aliceuser\n" })
	@DisplayName("空白（半角スペース・タブ・全角スペース・改行）を含むと、エラーになる")
	void whitespace(String userId) {
		assertTrue(logic.execute(userId).contains(ONLY_ALLOWED));
	}
}
