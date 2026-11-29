<%-- 
	userForm.jsp
	ユーザID, パスワード入力フォーム
 --%>
 
 <%-- 
	HTMLのエスケープ文字について
	参考サイト：
	https://magazine.techacademy.jp/magazine/12553
 --%>
 
<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ page import="model.User" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<% 
	// loginUserをリクエストスコープから取得する
	User loginUser = (User)request.getAttribute("loginUser");

	// registerUserをセッションスコープから取得する
	User registerUser = (User)session.getAttribute("registerUser");
	
	// editedUserをセッションスコープから取得する
	User editedUser = (User)session.getAttribute("editedUser");
	
	// userをセッションスコープから取得する
	User user = (User)session.getAttribute("user");
	
	String userId = "";
	
	if (registerUser != null) {
		userId = registerUser.getUserId();
	} else if (loginUser != null){
		userId = loginUser.getUserId();
	} else if (editedUser != null) {
		userId = editedUser.getUserId();
	} else if (user != null) {
		userId = user.getUserId();
	}
%>

<%-- パスワードは入力欄に埋め込まない（ページのHTMLにパスワードを残さないため。毎回入力してもらう） --%>
<label for="user-ID">
	ユーザーID<span class="error-message">（必須）</span>：<input type="text" name="user-ID" id="user-ID" value="<%= userId %>" required><br>
</label>

<c:choose>
	<%-- 入力画面に初めてアクセスしたとき --%>
	<c:when test="${errorMessageMap == null}" >
		<span class="error-message">※半角英数字と「-」「_」で8文字以上50文字以下</span><br>
		<span class="error-message">※空白・ほかの記号・全角文字は利用不可</span><br>
	</c:when>
	
	<%-- ユーザIDが登録できず、入力画面に戻ってきたとき --%>
	<c:otherwise>
		<%-- エラーメッセージがある場合は表示する --%>
		<c:forEach var="errorMessage" items="${errorMessageMap.get('userId')}" >
			<span class="error-message"><c:out value="${ errorMessage }" /></span><br>
		</c:forEach>
	</c:otherwise>
</c:choose>

<br>

<label for="pass-word">
	パスワード<span class="error-message">（必須）</span>：<input type="password" name="pass-word" id="pass-word" autocomplete="current-password" required><br>
</label>

<c:choose>
	<%-- 入力画面に初めてアクセスしたとき --%>
	<c:when test="${errorMessageMap == null}" >
		<span class="error-message">※半角英数記号8文字以上20文字以下</span><br>
		<span class="error-message">※半角、英数、記号はそれぞれ最低1文字ずつ使用してください</span><br>
		<span class="error-message">※使用可能な記号は !&quot;#$%&amp;&#39;()=-~^|&yen;`@{}[]+;*:&lt;&gt;,.?/_ です。</span><br>
		<span class="error-message">※空白文字は利用不可</span><br>
	</c:when>
	
	<%-- ユーザIDが登録できず、入力画面に戻ってきたとき --%>
	<c:otherwise>
		<%-- エラーメッセージがある場合は表示する --%>
		<c:forEach var="errorMessage" items="${errorMessageMap.get('passWord')}" >	
			<%-- <c:out>タグを使用すると、HTML特殊文字は自動的にエスケープされるため、ここでは<c:out>タグは使用していない --%>
			<span class="error-message">${ errorMessage }</span><br>
		</c:forEach>
	</c:otherwise>
</c:choose>

<br>
