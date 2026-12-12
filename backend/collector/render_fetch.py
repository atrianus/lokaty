"""Pobieranie stron renderowanych skryptami (przeglądarka Chromium przez Playwright), dla źródeł z "render": true.

Zachowuje się jak zwykły użytkownik: jedna strona, jedno wejście dziennie, uczciwy User-Agent. Przestrzega robots.txt:
gdy serwis zabrania pobierania adresu, nic nie pobieramy i źródło zostaje do ręcznego potwierdzenia.
Playwright jest potrzebny tylko dla takich źródeł (workflow instaluje go wtedy)."""
import urllib.parse, urllib.request, urllib.robotparser

USER_AGENT = "lokaty-change-detector/1.0 (+https://github.com/atrianus/lokaty)"


def allowed_by_robots(url, fetch_robots=None):
    """True, gdy robots.txt serwisu pozwala pobrać adres. Brak robots.txt (404) = wolno; błąd sieci = nie pobieramy."""
    u = urllib.parse.urlsplit(url)
    robots = f"{u.scheme}://{u.netloc}/robots.txt"
    rp = urllib.robotparser.RobotFileParser()
    try:
        if fetch_robots is not None:
            body = fetch_robots(robots)
        else:
            req = urllib.request.Request(robots, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(req, timeout=20) as r:
                body = r.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code in (404, 410)
    except Exception:
        return False
    rp.parse(body.splitlines())
    return rp.can_fetch(USER_AGENT, url) and rp.can_fetch("*", url)


def fetch_rendered(url, fetch_robots=None, final_url_sink=None):
    if not allowed_by_robots(url, fetch_robots):
        raise PermissionError("robots.txt zabrania pobrania tego adresu; potwierdzaj ofertę ręcznie")
    from playwright.sync_api import sync_playwright
    with sync_playwright() as p:
        browser = p.chromium.launch()
        try:
            page = browser.new_context(user_agent=USER_AGENT, locale="pl-PL").new_page()
            # „networkidle” nigdy nie następuje na stronach z ciągłymi skryptami analitycznymi (ING: timeout),
            # więc czekamy na samą treść, a potem krótko na doładowanie skryptami
            page.goto(url, wait_until="domcontentloaded", timeout=60000)
            try:
                page.wait_for_load_state("load", timeout=20000)
            except Exception:
                pass
            page.wait_for_timeout(4000)
            html = page.content()
            if final_url_sink is not None:
                final_url_sink[url] = page.url
            return html
        finally:
            browser.close()
