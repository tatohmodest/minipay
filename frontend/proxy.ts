import { NextResponse, type NextRequest } from "next/server";

/**
 * Next.js 16 "proxy" (formerly middleware): runs on the server BEFORE a page is sent, so redirects
 * happen with no flash of the wrong page.
 *   - Signed in (session cookie present) and opening "/", "/login" or "/signup"  -> straight to /wallet.
 *     The app behaves like an installed app: no landing page once you have an account.
 *   - Not signed in and opening /wallet or /admin -> /login.
 * It only checks that the cookie EXISTS (it can't read or verify the HttpOnly JWT's contents cheaply);
 * the backend still verifies the signature on every API call, and an expired cookie is cleared by the
 * app on the first 401 so this can't loop.
 */
export function proxy(req: NextRequest) {
  const signedIn = req.cookies.has("mp_session");
  const { pathname } = req.nextUrl;

  if (signedIn && (pathname === "/" || pathname === "/login" || pathname === "/signup")) {
    return redirectTo(req, "/wallet");
  }
  if (!signedIn && (pathname.startsWith("/wallet") || pathname.startsWith("/admin"))) {
    return redirectTo(req, "/login");
  }
  return NextResponse.next();
}

/** Clone nextUrl (which keeps the public host Nginx forwarded) and only change the path. */
function redirectTo(req: NextRequest, path: string) {
  const url = req.nextUrl.clone();
  url.pathname = path;
  url.search = "";
  return NextResponse.redirect(url);
}

export const config = {
  matcher: ["/", "/login", "/signup", "/wallet/:path*", "/admin/:path*"],
};
