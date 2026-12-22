"""Teste opcional em um desktop com Python, Chromium e Playwright."""
import os, tempfile, subprocess, shutil, time, base64
from playwright.sync_api import sync_playwright

with tempfile.TemporaryDirectory() as root, sync_playwright() as pw:
    env = dict(os.environ, PH_HOME=root, PH_BACKUP="0", PORT="19281", ADMIN_PORT="19282", PH_URL="http://127.0.0.1:19281")
    subprocess.run(["node","server.mjs","password"],input=b"senha-teste-123\n",env=env,check=True)
    proc = subprocess.Popen(["node","server.mjs"],env=env)
    try:
        browser = pw.chromium.launch(executable_path=os.getenv("CHROMIUM"))
        page = browser.new_page(viewport={"width":1280,"height":800})
        page.set_default_timeout(5000)
        page.goto("http://127.0.0.1:19282")
        page.fill("#pass","senha-teste-123")
        page.click("#login button")
        page.fill("#title","Viagem de férias")
        with page.expect_response("**/create") as resp:
            page.click("#create button")
        link = resp.value.json()["links"][0]["id"]
        page.wait_for_selector("#links button")
        phone = browser.new_page(viewport={"width":360,"height":780})
        phone.set_default_timeout(6000)
        phone.goto("http://127.0.0.1:19281/#"+link)
        phone.wait_for_selector("#drop")
        assert phone.inner_text("#event")=="Viagem de férias"
        image = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
        phone.set_input_files("#files",{"name":"foto.png","mimeType":"image/png","buffer":image})
        phone.get_by_text("Recebido pelo PhotoHub").wait_for()
        page.reload()
        page.get_by_text("foto.png",exact=False).wait_for()
        for p in [phone,page]:
            assert p.evaluate("document.documentElement.scrollWidth<=innerWidth")
        print("OK: login, convite, portal 360px, PNG, fila, painel 1280px")
        browser.close()
    finally:
        proc.terminate()
        proc.wait()
