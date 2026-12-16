import { act, createElement, StrictMode } from "react";
import { createRoot, Root } from "react-dom/client";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import useInjectDecoratorScript from "./useInjectScript";

function Decorator({ script }: { script?: string }) {
  useInjectDecoratorScript(script);
  return null;
}

describe("useInjectDecoratorScript", () => {
  let root: Root;

  function render(script?: string, strict = false) {
    const decorator = createElement(Decorator, { script });
    act(() => root.render(strict ? createElement(StrictMode, null, decorator) : decorator));
  }

  beforeEach(() => {
    vi.stubGlobal("IS_REACT_ACT_ENVIRONMENT", true);
    const container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
  });

  afterEach(() => {
    act(() => root.unmount());
    document.body.replaceChildren();
    vi.unstubAllGlobals();
  });

  test.each(["", "\n", "\n<!-- separator -->\n"])(
    "injects CSR fallback independently of whitespace and comments (%j)",
    (separator) => {
      render(
        '<div id="decorator-env" data-src="/decorator/csr"></div>' +
          separator +
          '<script src="/decorator/client.js" defer></script>',
      );

      const elements = document.body.querySelectorAll("#decorator-env, script");
      expect(Array.from(elements, (element) => element.tagName)).toEqual(["DIV", "SCRIPT"]);
      expect(elements[0].getAttribute("data-src")).toBe("/decorator/csr");
      expect(elements[1].getAttribute("src")).toBe("/decorator/client.js");
      expect(elements[1].hasAttribute("defer")).toBe(true);
    },
  );

  test("preserves SSR script content, attributes and order, ignoring other nodes", () => {
    const data = JSON.stringify({ language: "nb", text: "<>&" });
    const initialize = "/* initialize decorator */";

    render(`<!-- decorator -->
            <script id="__DECORATOR_DATA__" type="application/json">${data}</script>
            <script id="d-data-parser">${initialize}</script>
            <link rel="preload" href="/decorator/main.js" as="script">
            <script src="/decorator/main.js" type="module" nonce="test-nonce"></script>
            <noscript>Decorator requires JavaScript</noscript>
            <div id="unrelated">Unrelated content</div>`);

    const scripts = document.body.querySelectorAll("script");
    expect(scripts).toHaveLength(3);
    expect(scripts[0].id).toBe("__DECORATOR_DATA__");
    expect(scripts[0].type).toBe("application/json");
    expect(scripts[0].textContent).toBe(data);
    expect(scripts[1].id).toBe("d-data-parser");
    expect(scripts[1].textContent).toBe(initialize);
    expect(scripts[2].getAttribute("src")).toBe("/decorator/main.js");
    expect(scripts[2].type).toBe("module");
    expect(scripts[2].nonce).toBe("test-nonce");
    expect(document.body.querySelector("link, noscript, #unrelated")).toBeNull();
  });

  test("loads external scripts in order unless explicitly marked async", () => {
    render(
      '<script src="/decorator/first.js"></script>' +
        '<script src="/decorator/second.js" defer></script>' +
        '<script src="/decorator/async.js" async></script>',
    );

    const scripts = document.body.querySelectorAll("script");
    expect(Array.from(scripts, (script) => script.getAttribute("src"))).toEqual([
      "/decorator/first.js",
      "/decorator/second.js",
      "/decorator/async.js",
    ]);
    expect(scripts[0].async).toBe(false);
    expect(scripts[1].async).toBe(false);
    expect(scripts[2].hasAttribute("async")).toBe(true);
  });

  test.each([undefined, "", " \n<!-- no scripts -->", "<div>Unrelated content</div>"])(
    "allows decorator data to arrive after empty input (%j)",
    (script) => {
      render(script);
      expect(document.body.querySelector("#decorator-env, script")).toBeNull();

      render('<script src="/decorator/client.js"></script>');
      expect(document.body.querySelectorAll("script")).toHaveLength(1);
    },
  );

  test("injects only once across StrictMode effects and rerenders", () => {
    const script =
      '<div id="decorator-env" data-src="/decorator/csr"></div>' +
      '<script src="/decorator/client.js" defer></script>';

    render(script, true);
    render(script + "\n", true);

    expect(document.body.querySelectorAll("#decorator-env")).toHaveLength(1);
    expect(document.body.querySelectorAll("script")).toHaveLength(1);
  });
});
