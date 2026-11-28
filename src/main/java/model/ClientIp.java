/**
 * ClientIp.java
 * リクエストの送信元（利用者）のIPアドレスを求めるクラス
 *
 * 本番では、Apache（リバースプロキシ）がリクエストを受け取り、Tomcatへ転送している。
 * そのため、Tomcatから見た接続元（request.getRemoteAddr()）は、いつも Apache（127.0.0.1）になる。
 * Apache は、転送するときに X-Forwarded-For ヘッダーの末尾に、利用者のIPアドレスを追加する。
 *
 * X-Forwarded-For の扱い
 *   ・ヘッダーは利用者が自由に付けられるため、信用できるプロキシ（自分のサーバー内・プライベートネットワーク）
 *     から届いたときだけ使う。インターネットから直接届いたリクエストでは使わない
 *   ・利用者が偽の値を付けて送っても、Apache はその後ろに本当のIPアドレスを追加する。
 *     そのため、先頭ではなく「末尾」の値を使う（先頭の値を使うと、偽のIPアドレスで制限を逃れられてしまう）
 */
package model;

import javax.servlet.http.HttpServletRequest;

public final class ClientIp {

	private ClientIp() {}

	/**
	 * ofメソッド
	 * @param request リクエスト
	 * @return 利用者のIPアドレス
	 */
	public static String of(HttpServletRequest request) {
		return resolve(request.getRemoteAddr(), request.getHeader("X-Forwarded-For"));
	}

	/**
	 * resolveメソッド
	 * 接続元のアドレスと X-Forwarded-For ヘッダーから、利用者のIPアドレスを求める
	 * @param remoteAddr Tomcatから見た接続元のアドレス
	 * @param forwardedFor X-Forwarded-For ヘッダーの値（無ければnull）
	 * @return 利用者のIPアドレス
	 */
	public static String resolve(String remoteAddr, String forwardedFor) {
		if (!isTrustedProxy(remoteAddr) || forwardedFor == null) {
			return remoteAddr;
		}
		String[] parts = forwardedFor.split(",");
		String last = parts.length == 0 ? "" : parts[parts.length - 1].trim();
		return isIpAddress(last) ? last : remoteAddr;
	}

	// 信用できるプロキシか（ループバック・プライベートネットワークのアドレス）
	private static boolean isTrustedProxy(String addr) {
		if (addr == null) {
			return false;
		}
		if (addr.equals("::1") || addr.equals("0:0:0:0:0:0:0:1")) {
			return true;	// IPv6のループバック
		}
		String[] p = addr.split("\\.");
		if (p.length != 4) {
			return false;
		}
		try {
			int a = Integer.parseInt(p[0]);
			int b = Integer.parseInt(p[1]);
			return a == 127								// 127.0.0.0/8（ループバック）
					|| a == 10							// 10.0.0.0/8
					|| (a == 172 && b >= 16 && b <= 31)	// 172.16.0.0/12（Dockerのネットワークなど）
					|| (a == 192 && b == 168);			// 192.168.0.0/16
		} catch (NumberFormatException e) {
			return false;
		}
	}

	// IPアドレスとして使える文字だけか（ログや記録のキーに、おかしな文字列を入れないように）
	private static boolean isIpAddress(String s) {
		return !s.isEmpty() && s.length() <= 45 && s.matches("[0-9A-Fa-f.:]+");
	}
}
