// Xuất một file Markdown của nhóm (heading, đoạn, bảng, code, danh sách, trích dẫn, mermaid sequence) ra Word.
// Chạy:  node tools/md_to_docx.js docs/GIAI_THICH_DEMO.md "../seminar-slides/outputs/GIAI_THICH_DEMO_AR_VOCABULARY_LENS.docx"
// Cần thư viện npm `docx` (cài global là đủ: NODE_PATH="$(npm root -g)").
const fs = require("fs");
const path = require("path");
const {
  Document, Packer, Paragraph, TextRun, ExternalHyperlink, Table, TableRow, TableCell, WidthType, ShadingType,
  BorderStyle, AlignmentType, LevelFormat, HeadingLevel, Footer, PageNumber, TableLayoutType,
} = require("docx");

const [, , SRC, OUT] = process.argv;
if (!SRC || !OUT) { console.error("Cách dùng: node tools/md_to_docx.js <input.md> <output.docx>"); process.exit(1); }

// ── Style tokens (giống bộ slide Spatial Blueprint) ─────────────
const INK = "0E1A24", SOFT = "3D4F5C", MUTED = "6B7C88", MINT = "0A8F6A", AMBER = "B7791F", LINE = "D3DCD8";
const BODY = "Segoe UI", HEAD = "Bahnschrift", MONO = "Consolas";
const PAGE_W = 11906, MARGIN = 1134;              // A4, lề 2 cm
const CONTENT_W = PAGE_W - 2 * MARGIN;           // 9638 DXA

// ── Inline: **đậm**, `code`, [chữ](link) ─────────────────────────
function inline(text, base = {}) {
  const out = [];
  const re = /(\*\*([^*]+)\*\*)|(`([^`]+)`)|(\[([^\]]+)\]\(([^)]+)\))/g;
  let last = 0, m;
  const plain = (t, extra = {}) => { if (t) out.push(new TextRun({ text: t, ...base, ...extra })); };
  while ((m = re.exec(text))) {
    plain(text.slice(last, m.index));
    if (m[2]) out.push(...inline(m[2], { ...base, bold: true }));
    else if (m[4]) plain(m[4], { font: MONO, size: Math.round((base.size || 22) * 0.9), color: base.color === "FFFFFF" ? "FFFFFF" : "1F5E4C" });
    else if (m[6]) {
      const url = m[7];
      // Link tới file trong repo không mở được từ Word: giữ chữ, bỏ link.
      if (/^https?:/.test(url)) out.push(new ExternalHyperlink({ link: url, children: inline(m[6], { ...base, color: MINT, underline: {} }) }));
      else out.push(...inline(m[6].replace(/#L(\d+)(?:[–-]L(\d+))?/, (_, a, b) => (b ? ` dòng ${a}–${b}` : ` dòng ${a}`)),
        { ...base, color: base.color || INK }));
    }
    last = re.lastIndex;
  }
  plain(text.slice(last));
  return out;
}

const para = (text, opts = {}, run = {}) => new Paragraph({ children: inline(text, run), spacing: { after: 120, line: 300 }, ...opts });

// ── Bảng ─────────────────────────────────────────────────────────
const cellsOf = (row) => row.trim().replace(/^\|/, "").replace(/\|$/, "").split("|").map((c) => c.trim());
const visibleLen = (s) => s.replace(/\*\*|`|\[([^\]]+)\]\([^)]+\)/g, "$1").length;

function table(rows) {
  const header = cellsOf(rows[0]);
  const body = rows.slice(2).map(cellsOf);
  const n = header.length;
  // Độ rộng cột theo lượng chữ, mỗi cột tối thiểu 12% để cột ngắn không bị bóp.
  const weight = header.map((h, i) => Math.max(visibleLen(h), ...body.map((r) => Math.min(visibleLen(r[i] || ""), 160))));
  const total = weight.reduce((a, b) => a + b, 0);
  const minW = Math.round(CONTENT_W * 0.12);
  // Cột cũng phải đủ rộng cho từ dài nhất (vd "MediaPipe"), tránh gãy giữa từ.
  const longestWord = (s) => Math.max(0, ...s.replace(/\*\*|`/g, "").split(/[\s,·/]+/).map((w) => w.length));
  const wordMin = header.map((h, i) => Math.min(CONTENT_W * 0.3,
    Math.max(longestWord(h), ...body.map((r) => longestWord(r[i] || ""))) * 125 + 300));
  let widths = weight.map((w, i) => Math.max(minW, wordMin[i], Math.round(CONTENT_W * w / total)));
  const scale = CONTENT_W / widths.reduce((a, b) => a + b, 0);
  widths = widths.map((w) => Math.floor(w * scale));
  widths[n - 1] += CONTENT_W - widths.reduce((a, b) => a + b, 0);

  const border = { style: BorderStyle.SINGLE, size: 4, color: LINE };
  const cell = (text, i, isHead) => new TableCell({
    width: { size: widths[i], type: WidthType.DXA },
    shading: isHead ? { type: ShadingType.CLEAR, color: "auto", fill: "E8F3EF" } : undefined,
    margins: { top: 60, bottom: 60, left: 100, right: 100 },
    borders: { top: border, bottom: border, left: border, right: border },
    children: [new Paragraph({ children: inline(text, { size: 19, bold: isHead || undefined, color: isHead ? INK : SOFT }), spacing: { after: 0, line: 264 } })],
  });
  return new Table({
    width: { size: CONTENT_W, type: WidthType.DXA }, columnWidths: widths, layout: TableLayoutType.FIXED,
    rows: [
      new TableRow({ tableHeader: true, children: header.map((h, i) => cell(h, i, true)) }),
      ...body.map((r) => new TableRow({ cantSplit: true, children: header.map((_, i) => cell(r[i] || "", i, false)) })),
    ],
  });
}

// ── Code block: nền xám nhạt, Consolas, giữ thụt lề ─────────────
function codeBlock(lines) {
  const shade = { type: ShadingType.CLEAR, color: "auto", fill: "F1F4F3" };
  const side = { style: BorderStyle.SINGLE, size: 12, color: MINT, space: 6 };
  return lines.map((l, i) => new Paragraph({
    shading: shade, border: { left: side },
    spacing: { before: i === 0 ? 60 : 0, after: i === lines.length - 1 ? 160 : 0, line: 250 },
    indent: { left: 140 }, keepNext: i < lines.length - 1, keepLines: true,
    children: [new TextRun({ text: l.replace(/\t/g, "    ") || " ", font: MONO, size: 17, color: INK })],
  }));
}

// ── Mermaid sequenceDiagram → bảng các bước (Word không vẽ được mermaid) ─
function sequenceTable(lines) {
  const names = {};
  lines.forEach((l) => { const m = l.match(/^\s*participant\s+(\w+)\s+as\s+(.+)$/); if (m) names[m[1]] = m[2].trim(); });
  const steps = lines.map((l) => l.match(/^\s*(\w+)\s*-+>>\s*(\w+)\s*:\s*(.+)$/)).filter(Boolean)
    .map((m, i) => `| ${i + 1} | ${m[1] === m[2] ? names[m[1]] : `${names[m[1]]} → ${names[m[2]]}`} | ${m[3]} |`);
  return table(["| Bước | Luồng | Việc xảy ra |", "|---|---|---|", ...steps]);
}

// ── Danh sách: mỗi danh sách đánh số có instance riêng để đếm lại từ 1 ─
let listInstance = 0;
const numbering = {
  config: [
    { reference: "bullets", levels: [{ level: 0, format: LevelFormat.BULLET, text: "•", alignment: AlignmentType.LEFT,
      style: { paragraph: { indent: { left: 400, hanging: 260 } }, run: { color: MINT } } }] },
    { reference: "numbers", levels: [{ level: 0, format: LevelFormat.DECIMAL, text: "%1.", alignment: AlignmentType.LEFT,
      style: { paragraph: { indent: { left: 440, hanging: 300 } }, run: { bold: true, color: MINT } } }] },
  ],
};

// ── Đọc Markdown theo khối ──────────────────────────────────────
function convert(md) {
  const lines = md.replace(/\r/g, "").split("\n");
  const out = [];
  let i = 0, inNumbered = false;
  while (i < lines.length) {
    const l = lines[i];
    if (!/^\d+\.\s/.test(l)) inNumbered = false;
    if (!l.trim() || /^---+$/.test(l.trim())) { i++; continue; }
    if (l.startsWith("```")) {
      const lang = l.slice(3).trim(); const block = [];
      for (i++; i < lines.length && !lines[i].startsWith("```"); i++) block.push(lines[i]);
      i++;
      if (lang === "mermaid") out.push(sequenceTable(block), new Paragraph({ spacing: { after: 80 }, children: [] }));
      else out.push(...codeBlock(block));
      continue;
    }
    if (l.startsWith("|")) {
      const rows = [];
      for (; i < lines.length && lines[i].startsWith("|"); i++) rows.push(lines[i]);
      out.push(table(rows), new Paragraph({ spacing: { after: 120 }, children: [] }));
      continue;
    }
    let m;
    if ((m = l.match(/^(#{1,3})\s+(.*)$/))) {
      const level = m[1].length;
      if (level === 1) {
        out.push(new Paragraph({ children: inline(m[2], { font: HEAD, size: 44, bold: true, color: INK }), spacing: { after: 60 } }),
          new Paragraph({ children: [new TextRun({ text: "NHÓM 7 · SE405 · AR TRÊN THIẾT BỊ DI ĐỘNG · 30/11/2026", font: MONO, size: 17, color: MINT, bold: true })],
            spacing: { after: 240 }, border: { bottom: { style: BorderStyle.SINGLE, size: 8, color: MINT, space: 6 } } }));
      } else {
        out.push(new Paragraph({ heading: level === 2 ? HeadingLevel.HEADING_1 : HeadingLevel.HEADING_2, children: inline(m[2]) }));
      }
      i++; continue;
    }
    if (l.startsWith(">")) {
      const quote = [];
      for (; i < lines.length && lines[i].startsWith(">"); i++) quote.push(lines[i].replace(/^>\s?/, ""));
      out.push(new Paragraph({
        children: inline(quote.join(" "), { italics: true, color: INK }), spacing: { before: 60, after: 200, line: 300 },
        indent: { left: 200 }, shading: { type: ShadingType.CLEAR, color: "auto", fill: "FFF6E3" },
        border: { left: { style: BorderStyle.SINGLE, size: 18, color: AMBER, space: 8 } },
      }));
      continue;
    }
    if ((m = l.match(/^\d+\.\s+(.*)$/))) {
      if (!inNumbered) { listInstance++; inNumbered = true; }
      out.push(new Paragraph({ numbering: { reference: "numbers", level: 0, instance: listInstance }, children: inline(m[1]), spacing: { after: 80, line: 290 } }));
      i++; continue;
    }
    if ((m = l.match(/^\s*-\s+(.*)$/))) {
      out.push(new Paragraph({ numbering: { reference: "bullets", level: 0 }, children: inline(m[1]), spacing: { after: 80, line: 290 } }));
      i++; continue;
    }
    // Đoạn văn: gộp các dòng liền nhau.
    const buf = [];
    for (; i < lines.length && lines[i].trim() && !/^(#|\||```|>|\d+\.\s|\s*-\s|---)/.test(lines[i]); i++) buf.push(lines[i].trim());
    out.push(para(buf.join(" ")));
  }
  return out;
}

const md = fs.readFileSync(SRC, "utf8");
const doc = new Document({
  creator: "Nhóm 7 · SE405",
  title: "Giải thích demo AR Vocabulary Lens",
  numbering,
  styles: {
    default: { document: { run: { font: BODY, size: 22, color: SOFT } } },
    paragraphStyles: [
      { id: "Heading1", name: "Heading 1", basedOn: "Normal", next: "Normal", quickFormat: true,
        run: { font: HEAD, size: 30, bold: true, color: INK },
        paragraph: { spacing: { before: 360, after: 140 }, keepNext: true, keepLines: true, outlineLevel: 0 } },
      { id: "Heading2", name: "Heading 2", basedOn: "Normal", next: "Normal", quickFormat: true,
        run: { font: HEAD, size: 24, bold: true, color: MINT },
        paragraph: { spacing: { before: 240, after: 100 }, keepNext: true, keepLines: true, outlineLevel: 1 } },
    ],
  },
  sections: [{
    properties: { page: { size: { width: PAGE_W, height: 16838 }, margin: { top: MARGIN, bottom: MARGIN, left: MARGIN, right: MARGIN } } },
    footers: { default: new Footer({ children: [new Paragraph({ alignment: AlignmentType.RIGHT, children: [
      new TextRun({ text: "Giải thích demo AR Vocabulary Lens · trang ", font: MONO, size: 16, color: MUTED }),
      new TextRun({ children: [PageNumber.CURRENT], font: MONO, size: 16, color: MUTED }),
    ] })] }) },
    children: convert(md),
  }],
});

Packer.toBuffer(doc).then((buf) => {
  fs.mkdirSync(path.dirname(path.resolve(OUT)), { recursive: true });
  fs.writeFileSync(OUT, buf);
  console.log("Wrote", path.resolve(OUT));
});
