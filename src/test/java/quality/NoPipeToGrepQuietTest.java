/**
 * NoPipeToGrepQuietTest.java
 * 確認スクリプト（tools/*.sh）で、「set -o pipefail」と「... | grep -q」を組み合わせていないことを確かめるテスト（#66）
 *
 * grep -q は、見つけた時点で終わる。パイプの前のコマンド（curl など）がまだ書き込んでいると、
 * 書き込み先が無くなって失敗（終了コード 141）になり、pipefail ではパイプ全体が失敗になる。
 * その結果、「見つかった」のに「見つからない」と判定してしまう（出力が大きいときだけ起きるので、気づきにくい）。
 *
 * 代わりに、パイプを使わない書き方にする
 *   NG：curl -s "$URL" | grep -q '文言'
 *   OK：grep -q '文言' <<<"$(curl -s "$URL")"
 * うっかり書いてしまっても、このテストが失敗するので、PRの段階で気づける。
 *
 * tools フォルダが無いところ（docker compose のビルド。Dockerfile は pom.xml と src だけをコピーする）では、
 * 確かめるものが無いので、このテストはスキップする（GitHub Actions と tools/test.sh では実行される）
 */
package quality;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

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

class NoPipeToGrepQuietTest {

	private static final Path TOOLS = Paths.get("tools");

	// 「| grep -q」「| grep -qF」「| grep -Fq」など（q を含むオプションの grep にパイプで渡している）
	private static final Pattern FORBIDDEN = Pattern.compile("\\|\\s*grep\\s+-[A-Za-z]*q");

	@Test
	@DisplayName("pipefail のスクリプトで「... | grep -q」を使っていない")
	void noPipeToGrepQuiet() throws IOException {
		assumeTrue(Files.isDirectory(TOOLS), "tools フォルダが無いので、スキップします");
		List<String> found = new ArrayList<>();
		try (Stream<Path> files = Files.list(TOOLS)) {
			for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".sh")).sorted()::iterator) {
				List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
				if (lines.stream().noneMatch(l -> l.contains("pipefail"))) {
					continue;	// pipefail を使っていなければ、この問題は起きない
				}
				for (int i = 0; i < lines.size(); i++) {
					if (lines.get(i).trim().startsWith("#")) {
						continue;	// コメントの行は対象外
					}
					if (FORBIDDEN.matcher(lines.get(i)).find()) {
						found.add(file + ":" + (i + 1) + "  " + lines.get(i).trim());
					}
				}
			}
		}
		assertTrue(found.isEmpty(), "grep -q '文言' <<<\"$(コマンド)\" の形に書き換えてください（" + found.size() + "か所）\n"
				+ String.join("\n", found));
	}
}
