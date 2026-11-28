/**
 * InputIdCheckLogic.java
 * ユーザIDの入力チェックを実行するBOクラス
 *
 * ユーザIDに使える文字：半角英数字と「-」「_」だけ（8文字以上50文字以下）
 *   以前は、カタカナ・ひらがな・空白を1つずつ禁止する方式だったため、
 *   禁止し忘れた文字（漢字・記号・全角英数字など）が使えてしまっていた（#46）。
 *   使ってよい文字だけを決める方式にすると、決めていない文字はすべて使えなくなる。
 */
package model;

import java.util.ArrayList;
import java.util.regex.Pattern;

public class InputIdCheckLogic {

	// ユーザIDに使える文字（半角英数字と - _）
	private static final Pattern ALLOWED = Pattern.compile("[A-Za-z0-9_-]+");

	/**
	 * executeメソッド
	 * ユーザIDの入力チェックを行う
	 * @param userId ユーザID
	 * @return エラーメッセージのArrayList
	 */
	public ArrayList<String> execute(String userId) {

		// ユーザIDに関するエラーメッセージを格納するArrayList
		ArrayList<String> userIdErrorMessages = new ArrayList<>();

		// 入力されていない（パラメータが無い）場合は、空文字として扱う
		if (userId == null) {
			userId = "";
		}

		// ユーザIDの文字数をチェックする
		if (userId.length() < 8) {
			userIdErrorMessages.add("※ユーザIDは8文字以上で入力してください");
		}
		if (userId.length() > 50) {
			userIdErrorMessages.add("※ユーザIDは50文字以下で入力してください");
		}

		// 使える文字だけでできているかチェックする（空文字は、文字数のチェックでエラーにしている）
		if (!userId.isEmpty() && !ALLOWED.matcher(userId).matches()) {
			userIdErrorMessages.add("※ユーザIDは半角英数字と「-」「_」だけで入力してください（空白・ほかの記号・全角文字は使えません）");
		}

		return userIdErrorMessages;
	}
}
