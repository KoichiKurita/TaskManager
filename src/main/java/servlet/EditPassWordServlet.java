/**
 * EditPassWordServlet.java
 * パスワードの変更を処理するコントロールクラス
 * Getリクエストを受けると、パスワード入力画面を表示する
 * Postリクエストを受けると、入力されたパスワードを検証して確認画面を表示する。
 * 確認画面の「登録」ボタン（action=register）のPostリクエストでは、パスワードを変更する
 *
 * データを変更する操作（パスワードの変更）は、POSTでのみ受け付ける（CSRF対策）
 *
 * 現在のパスワードの確認には、ログインと同じ試行回数の制限（LoginAttemptLimiter）をかける
 * （ログイン中の画面を使って、現在のパスワードを総当たりで探されないように）
 */
package servlet;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import model.ClientIp;
import model.EditPassWordLogic;
import model.EscapeCharacterLogic;
import model.InputPwCheckLogic;
import model.LoginAttemptLimiter;
import model.LoginLogic;
import model.User;

/**
 * Servlet implementation class EditPassWordServlet
 */
@WebServlet("/EditPassWordServlet")
public class EditPassWordServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;
	
	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(EditPassWordServlet.class);
       
    /**
     * @see HttpServlet#HttpServlet()
     */
    public EditPassWordServlet() {
        super();
        // TODO Auto-generated constructor stub
    }

	/**
	 * doGetメソッド
	 * リクエストパラメータに応じて、パスワード入力画面とパスワード変更完了画面にフォワードする
	 * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		// TODO Auto-generated method stub

		// フォワード先
		String forwardPath = null;
		
		// 動作を決定するリクエストパラメータを取得
		String action = request.getParameter("action");
		
		if ("input".equals(action)) {
			// パスワードの入力をリクエストしたとき			
			
			// タスク入力フォーム(editTaskForm.jsp)をフォワード先に指定
			forwardPath = "WEB-INF/jsp/editPassWordForm.jsp";
			
		} else if ("register".equals(action)) {
			// この操作はPOSTでのみ受け付ける（GETでデータを変更しない。CSRF対策）
			response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
			return;
		} else {
			// actionが無い、または想定外の値の場合
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}
		
		// 遷移先へフォワード
		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
	}

	/**
	 * doPostメソッド
	 * 確認画面の「登録」ボタンの場合はパスワードを変更する。
	 * それ以外（入力画面からの送信）の場合は、入力されたパスワードを検証する。検証結果に応じて遷移先を変える。
	 * @see HttpServlet#doPost(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// 確認画面の「登録」ボタン（action=register）の場合
		if ("register".equals(request.getParameter("action"))) {
			registerPassWord(request, response);
			return;
		}

		
		// postされた現在のパスワード, 新しいパスワードを取得
		String currentPassWord = request.getParameter("current-pass-word");
		String newPassWord = request.getParameter("new-pass-word");
		String newPassWordConfirm = request.getParameter("new-pass-word-confirm");
		
		// 新しいパスワードの入力チェックを行う
		// パスワードの入力チェックは、エスケープする前の値で行う
		// （エスケープすると & が &amp; の5文字になるなど、文字数が変わってしまうため。#45）
		// ハッシュ化は、今までどおりエスケープした後の値で行う（保存済みのハッシュ値と照合できるように）
		InputPwCheckLogic iptPwChkLgcBo = new InputPwCheckLogic();
		ArrayList<String> newPwErrorMessageList = iptPwChkLgcBo.execute(newPassWord);
		ArrayList<String> newPwConfirmErrorMessageList = iptPwChkLgcBo.execute(newPassWordConfirm);
		
		// ユーザID, パスワードに含まれるHTML特殊文字をエスケープする
		EscapeCharacterLogic ecpCharLgcBo = new EscapeCharacterLogic();
		currentPassWord = ecpCharLgcBo.execute(currentPassWord);
		newPassWord = ecpCharLgcBo.execute(newPassWord);
		newPassWordConfirm = ecpCharLgcBo.execute(newPassWordConfirm);
		
		// セッションスコープからユーザー情報を取得
		HttpSession session = request.getSession();
		User loginUser = (User)session.getAttribute("user");
		
		ArrayList<String> CurrentPwErrorMessageList = new ArrayList<>();
		
		HashMap<String, ArrayList<String>> errorMessageMap = new HashMap<>();
		
		// 入力された現在のパスワードが正しいかチェックする
		// （セッションにはパスワードを保存していないので、ログインと同じ方法でDBのハッシュ値と照合する）
		// 失敗が続いている場合は、照合せずに断る（ログインと同じ制限。失敗の回数もログインと共通で数える）
		String clientIp = ClientIp.of(request);
		LoginAttemptLimiter limiter = LoginAttemptLimiter.getInstance();
		long lockSeconds = limiter.remainingLockSeconds(loginUser.getUserId(), clientIp);
		if (lockSeconds > 0) {
			log.warn("パスワードの変更：パスワードの失敗が続いているため拒否しました：user={} ip={}", loginUser.getUserId(), clientIp);
			CurrentPwErrorMessageList.add("※パスワードの入力の失敗が続いたため、一時的に受け付けを止めています。約"
					+ ((lockSeconds + 59) / 60) + "分後に、もう一度お試しください。");
		} else if (!new LoginLogic().execute(new User(loginUser.getUserId(), currentPassWord))) {
			// 正しくない場合、失敗を記録し、エラーメッセージを格納する
			limiter.recordFailure(loginUser.getUserId(), clientIp);
			log.warn("パスワードの変更：現在のパスワードが違います：user={} ip={}", loginUser.getUserId(), clientIp);
			CurrentPwErrorMessageList.add("※現在のパスワードが誤っております。");
		} else {
			// 正しい場合、そのユーザーの失敗の記録を消す
			limiter.recordSuccess(loginUser.getUserId());
		}
		
		// 新しいパスワードと確認用パスワードが一致しているかチェックを行う
		if (!(newPassWord.equals(newPassWordConfirm))){
			// 正しくない場合、エラーメッセージを格納する
			newPwConfirmErrorMessageList.add("※新しいパスワードが一致しません。");
		}
		
		errorMessageMap.put("currentPassWord", CurrentPwErrorMessageList);
		errorMessageMap.put("newPassWord" ,newPwErrorMessageList);
		errorMessageMap.put("newPassWordConfirm", newPwConfirmErrorMessageList);
		
		
		// フォワード先
		String forwardPath = null;
		
		// パスワードのエラーがない場合にのみデータベースへの接続を行い、処理のオーバーヘッドを減少させる
		if (errorMessageMap.get("currentPassWord").size() != 0 || errorMessageMap.get("newPassWord").size() != 0 || errorMessageMap.get("newPassWordConfirm").size() != 0) {
			// パスワードのエラーがある場合（エラーメッセージがある場合）	
			
			// リクエストスコープに現在のパスワード, 新しいパスワード, 確認用パスワードを保存
			request.setAttribute("requestCurrentPassWord", currentPassWord);
			request.setAttribute("requestNewPassWord", newPassWord);
			request.setAttribute("requestNewPassWordConfirm", newPassWordConfirm);
			
			// editPassWordForm.jspをフォワード先へ指定する
			forwardPath = "WEB-INF/jsp/editPassWordForm.jsp";
		
		} else {
			// 入力チェックでエラーがない場合（エラーメッセージがない場合）
			
			// 新しいパスワードでユーザ情報を作成する
			User newUser = new User(loginUser.getUserId(), newPassWord);
			
			// セッションスコープに新しいユーザ情報を保存
			session.setAttribute("newUser", newUser);
			
			// セッションスコープに現在のパスワード, 新しいパスワード, 確認用パスワードを保存
			session.setAttribute("sessionCurrentPassWord", currentPassWord);
			session.setAttribute("sessionNewPassWord", newPassWord);
			session.setAttribute("sessionNewPassWordConfirm", newPassWordConfirm);
			
			// editPassWordConfirm.jspをフォワード先へ指定する
			forwardPath = "WEB-INF/jsp/editPassWordConfirm.jsp";
			
		}
		
		// リクエストスコープにエラーメッセージを保存
		request.setAttribute("errorMessageMap", errorMessageMap);
		
		// 指定されたページへフォワード
		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
	}

	/**
	 * registerPassWordメソッド
	 * 確認画面で確認した新しいパスワード（セッションに保存したもの）を登録する
	 */
	private void registerPassWord(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// フォワード先
		String forwardPath = null;

		
		// パスワード登録をリクエストしたとき
		
		// セッションスコープに保存されている新しいパスワードを含んだユーザ情報を取得する
		HttpSession session = request.getSession();
		User newUser = (User)session.getAttribute("newUser");

		if (newUser == null) {
			// 確認画面を経由していない、または変更済み（画面の再読み込みによる二重送信など）
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}
		
		// 変更されたパスワードを登録する
		EditPassWordLogic edtPWLgcBo = new EditPassWordLogic();
		boolean result = edtPWLgcBo.execute(newUser);
		
		if (result) {
			// パスワードの登録に成功したとき
			
			// セッションスコープに保存されているログインユーザ情報を新しいパスワードのもので更新する
			session.setAttribute("user", newUser.withoutPassWord());	// 平文のパスワードは保存しない

			// 確認画面用に保存していた情報（平文のパスワードを含む）をセッションから削除する
			session.removeAttribute("newUser");
			session.removeAttribute("sessionCurrentPassWord");
			session.removeAttribute("sessionNewPassWord");
			session.removeAttribute("sessionNewPassWordConfirm");
			
			// editPassWordOK.jspをフォワード先に指定する
			forwardPath = "WEB-INF/jsp/editPassWordOK.jsp";
		} else {
			// パスワードの登録に失敗したとき
			// editPassWordNG.jspをフォワード先に指定
			forwardPath = "WEB-INF/jsp/editPassWordNG.jsp";
		}

		// 遷移先へフォワード
		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
	}

}
