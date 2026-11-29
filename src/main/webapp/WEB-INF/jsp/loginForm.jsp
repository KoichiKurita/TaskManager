<%-- 
	loginForm.jsp
	ログインページのViewファイル
 --%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title>ログイン - タスク管理アプリ</title>
</head>
<body>
	<h1>タスク管理アプリ　ログイン</h1>
	
	<%-- ユーザID, パスワード入力フォーム --%>
	<form action="LoginServlet" method="post">
		<%-- CSRF対策：セッションのトークンを一緒に送る --%>
		<input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
		<jsp:include page="userForm.jsp"></jsp:include>
		
		<%-- 入力されたユーザ情報が誤りがある場合、エラーメッセージを表示する --%>
		<c:if test="${errorMessageMap != null}" >
			<c:forEach var="errorMessage" items="${errorMessageMap.get('loginError')}" >
				<span class="error-message"><c:out value="${ errorMessage }" /></span><br>
			</c:forEach>
		</c:if>
		
		<br>
		
		<input type="submit" value="ログイン">
	</form>
	
	<br>
	
	<p>新規ユーザ登録は<a href="RegisterUserServlet?action=input">こちら</a></p>
	
	<p><a href="TopPageServlet">トップへ戻る</a></p>
	
	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>
</body>
</html>
