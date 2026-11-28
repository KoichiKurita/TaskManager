/**
 * ResetPassword.java
 * 管理者用：ユーザーのパスワードを再設定するツール（本番サーバー上で実行する）
 *
 * パスワードはハッシュ化して保存しているため、DBから元のパスワードを読み取ることはできない。
 * 忘れた場合は、このツールで新しいパスワードを設定し直す。
 * ハッシュ化には、デプロイされているアプリ自身のクラス（User・UsersDAO）を使うので、
 * アプリのログイン処理と必ず同じ方式でハッシュ化される。
 *
 * 実行方法（VPS上で。設定ファイルを読むためにsudoが必要）
 *   cd /opt/tomcat/webapps/TaskManager/WEB-INF
 *   sudo java -Dtaskmanager.config=/opt/tomcat/conf/taskmanager.properties \
 *     -cp "classes:lib/*" /tmp/ResetPassword.java ユーザーID
 *
 * 新しいパスワードは画面に表示されない形で入力する（コマンドの引数にすると、履歴に残るため）
 */
import java.io.Console;
import java.util.ArrayList;
import java.util.Arrays;

import dao.UsersDAO;
import model.EscapeCharacterLogic;
import model.InputPwCheckLogic;
import model.User;

public class ResetPassword {

	public static void main(String[] args) {

		if (args.length != 1) {
			System.err.println("使い方：java ... ResetPassword.java ユーザーID");
			System.exit(2);
		}
		String userId = args[0];

		// ユーザーが存在するか確認する
		UsersDAO dao = new UsersDAO();
		if (!dao.checkUser(userId)) {
			System.err.println("エラー：ユーザー「" + userId + "」は登録されていません");
			System.exit(1);
		}

		// 新しいパスワードを、画面に表示せずに2回入力してもらう
		Console console = System.console();
		if (console == null) {
			System.err.println("エラー：端末から実行してください（ssh -t でログインしているか確認）");
			System.exit(2);
		}
		char[] pw1 = console.readPassword("新しいパスワード：");
		char[] pw2 = console.readPassword("新しいパスワード（確認）：");
		if (pw1 == null || pw2 == null || !Arrays.equals(pw1, pw2)) {
			System.err.println("エラー：パスワードが一致しません");
			System.exit(1);
		}
		String newPassWord = new String(pw1);
		Arrays.fill(pw1, ' ');
		Arrays.fill(pw2, ' ');

		// アプリの新規登録と同じ入力チェックを行う
		ArrayList<String> errors = new InputPwCheckLogic().execute(newPassWord);
		if (!errors.isEmpty()) {
			System.err.println("エラー：パスワードが条件を満たしていません");
			for (String e : errors) {
				// エラーメッセージは画面表示用にHTMLエスケープされているので、元の記号に戻して表示する
				System.err.println("  " + e.replace("&quot;", "\"").replace("&amp;", "&")
						.replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&yen;", "\\"));
			}
			System.exit(1);
		}

		// 画面（ログイン・登録）と同じく、HTML特殊文字をエスケープしてからハッシュ化する
		// （画面側が & < > " ' をエスケープしてからハッシュ化しているため、揃えないとログインできない）
		newPassWord = new EscapeCharacterLogic().execute(newPassWord);

		// アプリと同じ方式（PBKDF2）でハッシュ化し、DBを更新する
		boolean result = dao.editPassWord(new User(userId, newPassWord));
		if (result) {
			System.out.println("ユーザー「" + userId + "」のパスワードを再設定しました");
		} else {
			System.err.println("エラー：パスワードを更新できませんでした");
			System.exit(1);
		}
	}
}
