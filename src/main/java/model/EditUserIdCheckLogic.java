/**
 * EditUserIdCheckLogic.java
 * ユーザIDの変更で、新しいユーザIDの入力チェックを実行するBOクラス（DBを使わない部分）
 *
 * チェックすること
 *   ・新規登録と同じ入力チェック（InputIdCheckLogic：8〜50文字、半角英数字と - _ だけ）
 *   ・今のユーザIDと同じではないこと
 * すでに使われていないかの確認（DBを使う）は、Servletで行う。
 * そのとき、大文字・小文字だけを変える場合（alice → Alice）は、自分自身が見つかってしまうので、確認しない
 * （DBの照合順序は、大文字・小文字を区別しない）。
 */
package model;

import java.util.ArrayList;

public class EditUserIdCheckLogic {

	/**
	 * executeメソッド
	 * @param currentUserId 今のユーザID
	 * @param newUserId 新しいユーザID（エスケープする前の値）
	 * @return エラーメッセージのArrayList
	 */
	public ArrayList<String> execute(String currentUserId, String newUserId) {
		ArrayList<String> errorMessages = new InputIdCheckLogic().execute(newUserId);

		if (newUserId != null && newUserId.equals(currentUserId)) {
			errorMessages.add("※今のユーザIDと同じです。新しいユーザIDを入力してください");
		}

		return errorMessages;
	}

	/**
	 * needsDuplicateCheckメソッド
	 * 新しいユーザIDが、すでに使われていないかを、DBで確認する必要があるか
	 * @param currentUserId 今のユーザID
	 * @param newUserId 新しいユーザID
	 * @return 大文字・小文字だけの変更でなければtrue
	 */
	public static boolean needsDuplicateCheck(String currentUserId, String newUserId) {
		return newUserId == null || !newUserId.equalsIgnoreCase(currentUserId);
	}
}
