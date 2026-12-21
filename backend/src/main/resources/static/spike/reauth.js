'use strict';

// Temporary script for task 2.1 (issue #39); the second PR of the task deletes it.
// Google returns the ID token in the URL fragment, which never reaches the server. This script
// removes the fragment from the address bar and history, then returns to the app with only the
// claims the test records. It never forwards the token, the email or the full sub.
(function () {
	// Only the Expo Go return address of the test is accepted, so the page is not an open redirect.
	const RETURN_URL = /^exp:\/\/[A-Za-z0-9.-]{1,253}(:\d{1,5})?\/--\/reauth$/;
	const NONCE = /^[A-Za-z0-9_-]{16,128}$/;
	const ERROR_CODE = /^[a-z_]{1,64}$/;

	const status = document.getElementById('status');
	const fragment = new URLSearchParams(window.location.hash.slice(1));
	window.history.replaceState(null, '', window.location.pathname);

	const returnUrl = fragment.get('state');
	if (!returnUrl || !RETURN_URL.test(returnUrl)) {
		status.textContent = 'Dirección de regreso no válida.';
		return;
	}

	function back(params) {
		window.location.replace(returnUrl + '?' + new URLSearchParams(params).toString());
	}

	function claimsOf(idToken) {
		const parts = idToken.split('.');
		if (parts.length !== 3) {
			return null;
		}
		try {
			const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
			return JSON.parse(atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '=')));
		} catch (e) {
			return null;
		}
	}

	async function shortHash(text) {
		const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
		return Array.from(new Uint8Array(digest).slice(0, 4), (b) => b.toString(16).padStart(2, '0')).join('');
	}

	async function run() {
		const error = fragment.get('error');
		if (error) {
			back({ error: ERROR_CODE.test(error) ? error : 'unknown' });
			return;
		}
		const idToken = fragment.get('id_token');
		const claims = idToken ? claimsOf(idToken) : null;
		if (!claims || !Number.isInteger(claims.iat) || typeof claims.sub !== 'string') {
			back({ error: 'invalid_token' });
			return;
		}
		const result = {
			iat: String(claims.iat),
			nonce: typeof claims.nonce === 'string' && NONCE.test(claims.nonce) ? claims.nonce : '',
			sub: await shortHash(claims.sub),
		};
		if (Number.isInteger(claims.auth_time)) {
			result.auth_time = String(claims.auth_time);
		}
		back(result);
	}

	run().catch(() => back({ error: 'page_error' }));
})();
