<%-- 
	registerUserConfirm.jsp
	登録するユーザ情報の入力確認ページのViewファイル
 --%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title>ユーザ登録 - タスク管理アプリ</title>
</head>
<body>
	<h1>ユーザ登録確認画面</h1>
	
	<p>下記の内容で登録してもよろしいですか？</p>
	
	<jsp:include page="displayUserInfo.jsp"></jsp:include>
	
	<button onclick="location.href='RegisterUserServlet?action=input'">入力画面に戻る</button>
	<%-- データを変更する操作はPOSTで送り、CSRF対策のトークンを付ける --%>
	<form action="RegisterUserServlet" method="post" class="inline-form">
		<input type="hidden" name="action" value="register">
		<input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
		<button type="submit">登録</button>
	</form>
	
	<br><br>
	
	<p><a href="TopPageServlet">トップへ戻る</a>（入力内容は破棄されます）</p>
	
	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>
	
</body>
</html>
