<%-- 
	editTaskConfirm.jsp
	編集するタスクの入力確認ページのViewファイル
 --%>
 
<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title>タスク編集 - タスク管理アプリ</title>
</head>
<body>
	<h1>タスク編集確認画面</h1>
	
	<p>下記の内容で登録してもよろしいですか？</p>
	
	<jsp:include page="displayTaskInfo.jsp"></jsp:include>
	
	<br>
	
	<button onclick="location.href='EditTaskServlet?action=input'">入力画面に戻る</button>
	<%-- データを変更する操作はPOSTで送り、CSRF対策のトークンを付ける --%>
	<form action="EditTaskServlet" method="post" class="inline-form">
		<input type="hidden" name="action" value="register">
		<input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
		<button type="submit">登録</button>
	</form>
	
	<br>
	
	<p><a href="TaskMenuServlet">タスク管理メニューへ戻る</a>（入力内容は破棄されます）</p>
	<p><a href="UserMenuServlet">ユーザ管理メニューへ</a>（入力内容は破棄されます）</p>
	<p><a href="MainMenuServlet">メインメニューへ</a>（入力内容は破棄されます）</p>
	
	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>
	
</body>
</html>
