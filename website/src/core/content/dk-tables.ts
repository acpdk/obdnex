import type { satteri } from "@astrojs/markdown-satteri";

type HastPlugin = NonNullable<NonNullable<Parameters<typeof satteri>[0]>["hastPlugins"]>[number];

export const dkTables: HastPlugin = {
  name: "dk-tables",
  element: {
    filter: ["table"],
    visit(node, ctx) {
      ctx.setProperty(node, "className", ["table"]);
      ctx.wrapNode(node, {
        type: "element",
        tagName: "div",
        properties: { className: ["table-wrap"], tabIndex: 0 },
        children: [],
      });
    },
  },
};
