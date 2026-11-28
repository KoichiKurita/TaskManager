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

	@Test
	@DisplayName("切り替えた後は、同じ条件・ページの一覧に戻る")
	void redirectKeepsQuery() {
		assertEquals("TaskMenuServlet?sort=priority&status=incomplete&priority=all&page=3",
				CompleteTaskServlet.taskMenuUrl("priority", "incomplete", "all", null, "3"));
	}

	@Test
	@DisplayName("条件が無ければ、既定の条件の1ページ目に戻る")
	void redirectDefaults() {
		assertEquals("TaskMenuServlet?sort=deadline_asc&status=all&priority=all&page=1",
				CompleteTaskServlet.taskMenuUrl(null, null, null, null, null));
	}

	@Test
	@DisplayName("おかしな値（ほかのサイトのURL・改行など）は、リダイレクト先のURLに入らない")
	void redirectIgnoresInvalid() {
		assertEquals("TaskMenuServlet?sort=deadline_asc&status=all&priority=all&page=1",
				CompleteTaskServlet.taskMenuUrl("//evil.example.com", "all\r\nSet-Cookie: a=b", "https://evil.example.com", null, "2\r\nLocation: x"));
	}

	@Test
	@DisplayName("キーワードはURLエンコードして引き継ぐ（改行などがヘッダーとして読まれない）")
	void redirectKeepsKeyword() {
		assertEquals("TaskMenuServlet?sort=deadline_asc&status=all&priority=all&keyword=%E4%BC%9A%E8%AD%B0+%26+a%3Db&page=1",
				CompleteTaskServlet.taskMenuUrl(null, null, null, "会議 & a=b", "1"));
		assertEquals("TaskMenuServlet?sort=deadline_asc&status=all&priority=all&keyword=x%0D%0ASet-Cookie%3A+a%3Db&page=1",
				CompleteTaskServlet.taskMenuUrl(null, null, null, "x\r\nSet-Cookie: a=b", "1"));
	}
}
