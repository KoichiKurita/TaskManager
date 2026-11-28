/**
 * ClientIpTest.java
 * ClientIp（利用者のIPアドレスを求める処理）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClientIpTest {

	@Test
	@DisplayName("X-Forwarded-For が無いときは、接続元のアドレスを使う")
	void noHeader() {
		assertEquals("203.0.113.5", ClientIp.resolve("203.0.113.5", null));
	}

	@Test
	@DisplayName("Apache（127.0.0.1）経由のときは、X-Forwarded-For の値を使う")
	void viaApache() {
		assertEquals("203.0.113.5", ClientIp.resolve("127.0.0.1", "203.0.113.5"));
	}

	@Test
	@DisplayName("偽の値の後ろに本当の値があるときは、末尾（本当の値）を使う")
	void spoofedValueIgnored() {
		assertEquals("203.0.113.5", ClientIp.resolve("127.0.0.1", "198.51.100.9, 203.0.113.5"));
	}

	@Test
	@DisplayName("インターネットから直接届いたリクエストの X-Forwarded-For は無視する")
	void untrustedSourceIgnored() {
		assertEquals("203.0.113.5", ClientIp.resolve("203.0.113.5", "198.51.100.9"));
	}

	@Test
	@DisplayName("IPv6のアドレスも扱える")
	void ipv6() {
		assertEquals("2001:db8::1", ClientIp.resolve("::1", "2001:db8::1"));
	}

	@Test
	@DisplayName("IPアドレスとしておかしな値は無視する")
	void invalidValueIgnored() {
		assertEquals("127.0.0.1", ClientIp.resolve("127.0.0.1", "<script>"));
	}
}
