/**
 * ErrorPageServletTest.java
 * ErrorPageServlet の、ステータスコードごとの見出しと説明のテスト
 */
package servlet;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorPageServletTest {

	@Test
	@DisplayName("ステータスコードごとに、見出しを出し分ける")
	void titleForEachStatus() {
		assertEquals("リクエストが正しくありません", ErrorPageServlet.messageFor(400)[0]);
		assertEquals("この操作は受け付けられませんでした", ErrorPageServlet.messageFor(403)[0]);
		assertEquals("ページが見つかりません", ErrorPageServlet.messageFor(404)[0]);
		assertEquals("この方法では操作できません", ErrorPageServlet.messageFor(405)[0]);
		assertEquals("エラーが発生しました", ErrorPageServlet.messageFor(500)[0]);
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "502", "503" })
	@DisplayName("500番台は、すべて「エラーが発生しました」にする")
	void serverErrors(String status) {
		assertEquals("エラーが発生しました", ErrorPageServlet.messageFor(Integer.parseInt(status))[0]);
	}

	@Test
	@DisplayName("想定していないステータスコードでも、見出しと説明を返す")
	void unknownStatus() {
		String[] message = ErrorPageServlet.messageFor(418);
		assertEquals(2, message.length);
		assertFalse(message[0].isEmpty());
		assertFalse(message[1].isEmpty());
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "400", "403", "404", "405", "500" })
	@DisplayName("画面に出す文章に、内部の情報（例外・Tomcat・Java）を含めない")
	void noInternalInformation(String status) {
		for (String text : ErrorPageServlet.messageFor(Integer.parseInt(status))) {
			assertFalse(text.contains("Exception"), text);
			assertFalse(text.contains("Tomcat"), text);
			assertFalse(text.contains("Java"), text);
		}
	}
}
