/**
 * DataAccessException.java
 * DBの処理中に例外（SQLException）が起きたことを表す例外
 *
 * 以前のDAOは、SQLException を握りつぶして null や false を返していた。
 * そのため、DBが止まっていても「タスクが0件」「パスワードが違う」のように見え、
 * 利用者にも管理者にも、本当の原因が分からなかった。
 *
 * この例外は RuntimeException なので、途中のクラスで catch や throws を書かなくてよい。
 * そのまま上に投げられ、web.xml の error-page の設定により ErrorPageServlet が受け取って、
 * ログに記録し、共通のエラーページ（500）を表示する。
 */
package dao;

public class DataAccessException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	/**
	 * コンストラクタ
	 * @param message どの処理で起きたか（メソッド名など）
	 * @param cause 元の例外（SQLException）
	 */
	public DataAccessException(String message, Throwable cause) {
		super(message, cause);
	}
}
