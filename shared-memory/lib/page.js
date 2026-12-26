import { readFileSync } from "node:fs";

/** Where AIs find the page. It has the version in it, because some keep a page that they have seen before. */
export const VERSION = "3.5.0";
export const PAGE = `ui://jarvis/brain-${VERSION}.html`;
export const PAGE_TYPE = "text/html;profile=mcp-app";

const file = (name) => readFileSync(new URL(`../page/${name}`, import.meta.url), "utf8");
let whole;

/** The one page that shows the owner's brain, wherever it is opened. It is complete in itself and holds nothing of what is remembered. */
export const page = () => (whole ??= file("brain.html").replace(/<script src="([\w.-]+)"><\/script>/g, (_, name) => `<script>${file(name)}</script>`)
  .replace(/url\((sans_\w+\.ttf)\)/g, (_, name) => `url(data:font/ttf;base64,${readFileSync(new URL(`../page/${name}`, import.meta.url)).toString("base64")})`));
