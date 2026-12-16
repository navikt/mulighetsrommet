import { useEffect, useRef } from "react";

/*
 * Injiser script-elementet til dekoratøren og en tilhørende div.
 * useEffect()-hooken sørger for at dette gjøres utelukkende client-side,
 * for ellers vil dekoratøren manipulere DOM-en og forstyrre hydreringen.
 */

export const useInjectDecoratorScript = (script?: string) => {
  const isInjected = useRef(false);

  useEffect(() => {
    if (script && !isInjected.current) {
      const parser = new DOMParser();
      const parsedDocument = parser.parseFromString(script, "text/html");

      const elements = parsedDocument.querySelectorAll<HTMLElement>("script, div#decorator-env");

      elements.forEach((element) => {
        document.body.appendChild(createHtmlElement(element));
      });

      isInjected.current = elements.length > 0;
    }
  }, [script]);
};

const createHtmlElement = (source: HTMLElement) => {
  const element = document.createElement(source.tagName.toLowerCase());

  if (element instanceof HTMLScriptElement) {
    element.async = false;
  }

  for (const { name, value } of Array.from(source.attributes)) {
    element.setAttribute(name, value);
  }

  element.textContent = source.textContent;

  return element;
};

export default useInjectDecoratorScript;
