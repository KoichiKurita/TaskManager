/**
 * LoginCheckFilterTest.java
 * LoginCheckFilter の「ログインが必要かどうか」の判定のテスト
 */
package filter;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LoginCheckFilterTest {

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "/MainMenuServlet", "/TaskMenuServlet", "/UserMenuServlet", "/AddTaskServlet",
			"/EditTaskServlet", "/DeleteTaskServlet", "/EditPassWordServlet", "/LogoutServlet",
			"/DeleteUserServlet", "/EditUserIdServlet",
			"/CompleteTaskServlet" })
	@DisplayName("ログイン後のページは、ログインが必要")
	void protectedPages(String path) {
		assertTrue(LoginCheckFilter.requiresLogin("servlet" + path.replace('/', '.'), path));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "/TopPageServlet", "/LoginServlet", "/RegisterUserServlet", "/health", "/error" })
	@DisplayName("トップページ・ログイン・新規登録・ヘルスチェック・エラーページは、ログインが不要")
	void publicPages(String path) {
		assertFalse(LoginCheckFilter.requiresLogin("servlet" + path.replace('/', '.'), path));
	}

	@Test
	@DisplayName("新しく追加したServletは、何もしなくても、ログインが必要になる")
	void newServletRequiresLogin() {
		assertTrue(LoginCheckFilter.requiresLogin("servlet.NewFeatureServlet", "/NewFeatureServlet"));
	}

	@Test
	@DisplayName("CSSなどの静的ファイルと、存在しないURL（Tomcatの default・jsp が処理する）は対象外")
	void containerServlets() {
		assertFalse(LoginCheckFilter.requiresLogin("default", "/css/style.css"), "CSS");
		assertFalse(LoginCheckFilter.requiresLogin("default", "/no-such-page"), "存在しないURL");
		assertFalse(LoginCheckFilter.requiresLogin("jsp", "/no-such-page.jsp"), "存在しないJSP");
	}

	@Test
	@DisplayName("ログインが不要なページの一覧は、意図したものだけ（増やすときは、このテストも直す）")
	void publicPathsAreIntended() {
		assertEquals(Set.of("/TopPageServlet", "/LoginServlet", "/RegisterUserServlet", "/health", "/error"),
				LoginCheckFilter.PUBLIC_PATHS);
	}

	@Test
	@DisplayName("ログインが不要なページの一覧に、存在しないServlet（書き間違い）が無い")
	void publicPathsExist() throws IOException {
		Set<String> servletPaths = new TreeSet<>();
		Pattern webServlet = Pattern.compile("@WebServlet\\(\"([^\"]+)\"\\)");
		try (Stream<Path> files = Files.walk(Paths.get("src", "main", "java"))) {
			for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
				Matcher m = webServlet.matcher(Files.readString(file, StandardCharsets.UTF_8));
				while (m.find()) {
					servletPaths.add(m.group(1));
				}
			}
		}
		for (String path : LoginCheckFilter.PUBLIC_PATHS) {
			assertTrue(servletPaths.contains(path), path + " という @WebServlet がありません（見つかったもの：" + servletPaths + "）");
		}
	}
}
