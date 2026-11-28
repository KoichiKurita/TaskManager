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

	private final InputIdCheckLogic logic = new InputIdCheckLogic();

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "aliceuser", "user0001", "a1234567890123456789012345678901234567890123456789" })
	@DisplayName("8〜50文字の半角英数は、エラーにならない")
	void valid(String userId) {
		assertEquals(List.of(), logic.execute(userId));
	}

	@Test
	@DisplayName("7文字以下・空文字は「8文字以上」のエラーになる")
	void tooShort() {
		assertTrue(logic.execute("user001").contains("※ユーザIDは8文字以上で入力してください"), "7文字");
		assertTrue(logic.execute("").contains("※ユーザIDは8文字以上で入力してください"), "空文字");
	}

	@Test
	@DisplayName("51文字以上は「50文字以下」のエラーになる")
	void tooLong() {
		assertTrue(logic.execute("a".repeat(51)).contains("※ユーザIDは50文字以下で入力してください"));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "aliceユーザー", "aliceゆーざー", "aliceﾕｰｻﾞｰ01" })
	@DisplayName("カタカナ・ひらがな・半角カナを含むと「半角英数」のエラーになる")
	void kana(String userId) {
		assertTrue(logic.execute(userId).contains("※ユーザIDは半角英数で入力してください"));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "alice user", "alice\tuser", "alice　user", "aliceuser\n" })
	@DisplayName("空白（半角スペース・タブ・全角スペース・改行）を含むと「空白」のエラーになる")
	void whitespace(String userId) {
		assertTrue(logic.execute(userId).contains("※ユーザIDに空白を含めないでください。"));
	}
}
