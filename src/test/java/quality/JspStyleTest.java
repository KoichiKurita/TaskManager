/**
 * JspStyleTest.java
 * JSPの見た目の書き方の決まりを確かめるテスト（#72）
 *
 *   1. JSPに style・align・border の属性を書かない（見た目は css/style.css にまとめる）
 *      ・画面ごとにばらばらに書くと、スマホ向けの調整（@media）が効かず、直すときに全部の画面を探すことになる
 *   2. head のある画面は、すべて commonHead.jspf を読み込む
 *      ・読み込みを忘れると、その画面だけ viewport（スマホの幅に合わせる指定）と style.css が無くなる
 *
 * うっかり書いてしまっても、このテストが失敗するので、PRの段階で気づける。
 */
package quality;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JspStyleTest {

	private static final Path JSP_DIR = Paths.get("src", "main", "webapp", "WEB-INF", "jsp");

	// HTMLの属性としての style= ・ align= ・ border=（前に空白があるもの）
	private static final Pattern FORBIDDEN = Pattern.compile("\\s(style|align|border)\\s*=");

	// JSPのコメント（<%-- … --%>）。説明の中に「style」などと書いてあっても、対象外にする
	private static final Pattern JSP_COMMENT = Pattern.compile("<%--.*?--%>", Pattern.DOTALL);

	private static List<Path> jspFiles() throws IOException {
		try (Stream<Path> files = Files.list(JSP_DIR)) {
			return files.filter(p -> p.toString().endsWith(".jsp")).sorted().toList();
		}
	}

	private static String readWithoutComments(Path file) throws IOException {
		return JSP_COMMENT.matcher(Files.readString(file, StandardCharsets.UTF_8)).replaceAll("");
	}

	@Test
	@DisplayName("JSPに style・align・border の属性を書いていない")
	void noInlineStyle() throws IOException {
		List<String> found = new ArrayList<>();
		for (Path file : jspFiles()) {
			String[] lines = readWithoutComments(file).split("\n");
			for (String line : lines) {
				Matcher m = FORBIDDEN.matcher(line);
				if (m.find()) {
					found.add(file.getFileName() + "  " + line.trim());
				}
			}
		}
		assertTrue(found.isEmpty(), "見た目は css/style.css のクラスにしてください（" + found.size() + "か所）\n"
				+ String.join("\n", found));
	}

	@Test
	@DisplayName("head のある画面は、すべて commonHead.jspf を読み込んでいる")
	void commonHeadIncluded() throws IOException {
		List<String> missing = new ArrayList<>();
		int pages = 0;
		for (Path file : jspFiles()) {
			String text = readWithoutComments(file);
			if (!text.contains("<head>")) {
				continue;	// 画面の一部（footer.jsp・taskForm.jsp など）は対象外
			}
			pages++;
			if (!text.contains("<%@ include file=\"/WEB-INF/jsp/commonHead.jspf\" %>")) {
				missing.add(file.getFileName().toString());
			}
		}
		assertTrue(pages > 0, "画面のJSPが見つかりません");
		assertTrue(missing.isEmpty(), "commonHead.jspf を読み込んでいない画面があります：" + missing);
	}
}
