/**
 * AppLifecycleListenerTest.java
 * AppLifecycleListener のうち、CSSのURLに付けるバージョンの決め方のテスト（#83）
 */
package listener;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppLifecycleListenerTest {

	@Test
	@DisplayName("GitHub Actions のビルド（コミットIDが40桁）なら、コミットIDの先頭7桁")
	void commit() {
		assertEquals("7d61e90", AppLifecycleListener.assetVersion("7d61e90fe143077d7841a03a987564cbd5128881", 123L));
	}

	@Test
	@DisplayName("ローカルのビルド（local）や、読めなかったとき（null）は、起動した時刻")
	void local() {
		assertEquals("1795913695288", AppLifecycleListener.assetVersion("local", 1795913695288L));
		assertEquals("1795913695288", AppLifecycleListener.assetVersion(null, 1795913695288L));
	}

	@Test
	@DisplayName("40桁の16進数でない値は使わない（URLにおかしな文字が入らないように）")
	void invalid() {
		assertEquals("5", AppLifecycleListener.assetVersion("\"><script>", 5L));
		assertEquals("5", AppLifecycleListener.assetVersion("7D61E90FE143077D7841A03A987564CBD5128881", 5L));
	}
}
