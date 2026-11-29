<%--
	topPage.jsp
	トップページのViewファイル
 --%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title>タスク管理アプリ</title>
</head>
<body>
	<h1>タスク管理アプリ</h1>

	<%-- 訪問者番号が取得できた場合のみ表示する（DBエラー時は非表示） --%>
	<c:if test="${not empty visitorNo}">
		<p>あなたは通算<c:out value="${visitorNo}" />人目の利用者です。</p>
	</c:if>

	<p>メニュー</p>

	<ul>
		<li><a href="LoginServlet">ログイン</a>
		<li><a href="RegisterUserServlet?action=input">新規ユーザー登録</a></li>
	</ul>

	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>
</body>
</html>
