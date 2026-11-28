/**
 * NoSystemOutTest.java
 * 本番のコードで、System.out・System.err・printStackTrace を使っていないことを確かめるテスト
 *
 * ログは SLF4J（Logger）で出力する。System.out などを使うと、
 * 日時やレベル（重要度）が付かず、logback.xml の設定も効かないため。
 * うっかり書いてしまっても、このテストが失敗するので、PRの段階で気づける。
 *
 * 対象外：src/main/java/test・src/main/java/other（mainメソッドで動かす、手作業の確認用プログラム）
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
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NoSystemOutTest {

	private static final Path SOURCE_ROOT = Paths.get("src", "main", "java");
	private static final List<Path> EXCLUDED = List.of(SOURCE_ROOT.resolve("test"), SOURCE_ROOT.resolve("other"));
	private static final Pattern FORBIDDEN = Pattern.compile("System\\.(out|err)\\.print|\\.printStackTrace\\(");

	@Test
	@DisplayName("本番のコードで System.out・System.err・printStackTrace を使っていない")
	void noSystemOut() throws IOException {
		List<String> found = new ArrayList<>();
		try (Stream<Path> files = Files.walk(SOURCE_ROOT)) {
			for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
				if (EXCLUDED.stream().anyMatch(file::startsWith)) {
					continue;
				}
				List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
				for (int i = 0; i < lines.size(); i++) {
					String code = lines.get(i).replaceFirst("//.*$", "");	// 行末のコメントは対象外
					if (FORBIDDEN.matcher(code).find()) {
						found.add(file + ":" + (i + 1) + "  " + lines.get(i).trim());
					}
				}
			}
		}
		assertTrue(found.isEmpty(), "Logger（SLF4J）に置き換えてください（" + found.size() + "か所）\n" + String.join("\n", found));
	}
}
