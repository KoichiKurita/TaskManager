/**
 * CompleteTaskServletTest.java
 * CompleteTaskServlet の、completed パラメータの読み取りのテスト
 */
package servlet;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CompleteTaskServletTest {

	@Test
	@DisplayName("\"true\" は完了、\"false\" は未完了")
	void trueAndFalse() {
		assertEquals(Boolean.TRUE, CompleteTaskServlet.parseCompleted("true"));
		assertEquals(Boolean.FALSE, CompleteTaskServlet.parseCompleted("false"));
	}

	// 表示名を「」で囲む（値が空文字のとき、表示名が空になってエラーになるため）
	@ParameterizedTest(name = "「{0}」")
	@ValueSource(strings = { "", "TRUE", "1", "yes", "true " })
	@DisplayName("それ以外の値は受け付けない（null を返し、Servletは400にする）")
	void invalid(String value) {
		assertNull(CompleteTaskServlet.parseCompleted(value));
	}

	@Test
	@DisplayName("パラメータが無い場合も受け付けない")
	void missing() {
		assertNull(CompleteTaskServlet.parseCompleted(null));
	}
}
