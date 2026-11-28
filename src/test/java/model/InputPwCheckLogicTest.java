/**
 * InputPwCheckLogicTest.java
 * InputPwCheckLogic（パスワードの入力チェック）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InputPwCheckLogicTest {

	private static final String NEED_ALL_KINDS = "※パスワードは英字、数字、記号を各最低1回以上使用してください";
	private static final String NO_SPACE = "※パスワードに空白を含めないでください。";

	private final InputPwCheckLogic logic = new InputPwCheckLogic();

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "Passw0rd!", "abc123_x", "Aa1!Aa1!Aa1!Aa1!Aa1!" })
	@DisplayName("8〜20文字で、英字・数字・記号を含むパスワードは、エラーにならない")
	void valid(String passWord) {
		assertEquals(List.of(), logic.execute(passWord));
	}

	@Test
	@DisplayName("7文字以下は「8文字以上」、21文字以上は「20文字以下」のエラーになる")
	void length() {
		assertTrue(logic.execute("Pa0rd!x").contains("※パスワードは8文字以上で入力してください"), "7文字");
		assertTrue(logic.execute("Aa1!Aa1!Aa1!Aa1!Aa1!x").contains("※パスワードは20文字以下で入力してください"), "21文字");
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "password", "12345678", "!!!!!!!!", "password1", "password!", "12345678!" })
	@DisplayName("英字・数字・記号のどれかが無いと、エラーになる")
	void needAllKinds(String passWord) {
		assertTrue(logic.execute(passWord).contains(NEED_ALL_KINDS));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "Passw0rd! x", "Passw0rd!\tx", "Passw0rd!　x" })
	@DisplayName("空白（半角スペース・タブ・全角スペース）を含むと「空白」のエラーになる")
	void whitespace(String passWord) {
		assertTrue(logic.execute(passWord).contains(NO_SPACE));
	}
}
