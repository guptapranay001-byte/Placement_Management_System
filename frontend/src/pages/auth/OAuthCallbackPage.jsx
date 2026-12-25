import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AlertCircle, ArrowLeft, Loader2 } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { authService } from '../../services/authService';
import { parseApiError } from '../../utils/apiError';
import { getHomeRouteForRole } from '../../utils/roleRoutes';
import { parseOAuthFragment, resolveOAuthErrorMessage } from '../../features/auth/oauthUtils';

export default function OAuthCallbackPage() {
  const navigate = useNavigate();
  const { completeOAuthSession } = useAuth();
  const handledRef = useRef(false);
  const exchangePromiseRef = useRef(null);
  const initialErrorRef = useRef('');
  const [error, setError] = useState('');

  useEffect(() => {
    if (!handledRef.current) {
      handledRef.current = true;

      const { code, error: oauthError, message } = parseOAuthFragment(window.location.hash);

      // Immediately strip sensitive single-use handoff code or error fragment from browser history.
      if (window.location.hash) {
        window.history.replaceState(null, '', `${window.location.pathname}${window.location.search}`);
      }

      if (oauthError) {
        initialErrorRef.current = resolveOAuthErrorMessage(oauthError, message);
      } else if (!code) {
        initialErrorRef.current = 'Missing OAuth authorization code. Please sign in again.';
      } else {
        exchangePromiseRef.current = authService.exchangeOAuthCode(code);
      }
    }

    if (initialErrorRef.current) {
      setError(initialErrorRef.current);
      return undefined;
    }

    const exchangePromise = exchangePromiseRef.current;
    if (!exchangePromise) {
      return undefined;
    }

    let active = true;
    exchangePromise
      .then((authData) => {
        if (!active) return;
        completeOAuthSession(authData);
        navigate(getHomeRouteForRole(authData.user.role), { replace: true });
      })
      .catch((err) => {
        if (!active) return;
        const parsed = parseApiError(err, 'Google sign-in failed or the handoff code expired.');
        setError(parsed.message);
      });

    return () => {
      active = false;
    };
  }, [completeOAuthSession, navigate]);

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
        {error ? (
          <div className="space-y-4">
            <div className="flex items-start gap-3 rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-700">
              <AlertCircle className="mt-0.5 h-5 w-5 shrink-0" />
              <div>
                <p className="font-semibold">Google Sign-In Failed</p>
                <p className="mt-1">{error}</p>
              </div>
            </div>
            <Link
              to="/student/login"
              className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-blue-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-blue-800"
            >
              <ArrowLeft className="h-4 w-4" />
              Return to Sign In
            </Link>
          </div>
        ) : (
          <div role="status" aria-live="polite" className="flex flex-col items-center gap-3 py-6 text-center">
            <Loader2 className="h-8 w-8 animate-spin text-blue-700" />
            <h1 className="text-lg font-semibold text-slate-900">Completing Google Sign-In</h1>
            <p className="text-sm text-slate-600">
              Verifying your institutional session with PlaceTrack...
            </p>
          </div>
        )}
      </div>
    </div>
  );
}
