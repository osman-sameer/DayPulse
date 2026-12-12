'use strict';

/**
 * DayPulse Product Design Document & User Manual (.docx Builder)
 * --------------------------------------------------------------
 * Zero-dependency Node.js OpenXML (.docx) generator.
 * Embeds all rendered UI screen illustrations from docs/images/*.png into:
 *   docs/DayPulse_Product_Design_and_User_Manual.docx
 *
 * Usage:
 *   node docs/render_manual_images.js
 *   node docs/build_product_manual.js
 */

const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const IMAGES_DIR = path.join(__dirname, 'images');
const OUTPUT_DOCX = path.join(__dirname, 'DayPulse_Product_Design_and_User_Manual.docx');

const DOC_VERSION = '2.20';
const DOC_DATE = 'December 2026';

// --- Minimal Spec-Compliant ZIP Writer (Zero Dependencies) ---

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let i = 0; i < 256; i++) {
    let c = i;
    for (let k = 0; k < 8; k++) {
      c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
    }
    table[i] = c >>> 0;
  }
  return table;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

function buildZip(entries) {
  // entries: Array<{ name: string, data: Buffer, compress?: boolean }>
  const localChunks = [];
  const centralChunks = [];
  let offset = 0;

  for (const entry of entries) {
    const nameBuf = Buffer.from(entry.name.replace(/\\/g, '/'), 'utf8');
    const raw = Buffer.isBuffer(entry.data) ? entry.data : Buffer.from(entry.data, 'utf8');
    const shouldCompress = entry.compress !== false;
    const compressed = shouldCompress ? zlib.deflateRawSync(raw, { level: 6 }) : raw;
    const method = shouldCompress ? 8 : 0;
    const crc = crc32(raw);

    // Local File Header (30 bytes + name)
    const lh = Buffer.alloc(30);
    lh.writeUInt32LE(0x04034b50, 0);
    lh.writeUInt16LE(20, 4);         // version needed
    lh.writeUInt16LE(0x0800, 6);     // UTF-8 flag
    lh.writeUInt16LE(method, 8);
    lh.writeUInt16LE(0, 10);         // mod time
    lh.writeUInt16LE(0x5421, 12);    // mod date
    lh.writeUInt32LE(crc, 14);
    lh.writeUInt32LE(compressed.length, 18);
    lh.writeUInt32LE(raw.length, 22);
    lh.writeUInt16LE(nameBuf.length, 26);
    lh.writeUInt16LE(0, 28);

    localChunks.push(lh, nameBuf, compressed);

    // Central Directory Header (46 bytes + name)
    const ch = Buffer.alloc(46);
    ch.writeUInt32LE(0x02014b50, 0);
    ch.writeUInt16LE(20, 4);         // version made by
    ch.writeUInt16LE(20, 6);         // version needed
    ch.writeUInt16LE(0x0800, 8);     // UTF-8 flag
    ch.writeUInt16LE(method, 10);
    ch.writeUInt16LE(0, 12);
    ch.writeUInt16LE(0x5421, 14);
    ch.writeUInt32LE(crc, 16);
    ch.writeUInt32LE(compressed.length, 20);
    ch.writeUInt32LE(raw.length, 24);
    ch.writeUInt16LE(nameBuf.length, 28);
    ch.writeUInt16LE(0, 30);
    ch.writeUInt16LE(0, 32);
    ch.writeUInt16LE(0, 34);
    ch.writeUInt16LE(0, 36);
    ch.writeUInt32LE(0, 38);
    ch.writeUInt32LE(offset, 42);

    centralChunks.push(ch, nameBuf);
    offset += lh.length + nameBuf.length + compressed.length;
  }

  const centralDir = Buffer.concat(centralChunks);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0);
  eocd.writeUInt16LE(0, 4);
  eocd.writeUInt16LE(0, 6);
  eocd.writeUInt16LE(entries.length, 8);
  eocd.writeUInt16LE(entries.length, 10);
  eocd.writeUInt32LE(centralDir.length, 12);
  eocd.writeUInt32LE(offset, 16);
  eocd.writeUInt16LE(0, 20);

  return Buffer.concat([...localChunks, centralDir, eocd]);
}

// --- OpenXML Helpers ---

function esc(text) {
  return String(text || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

function readPngSize(buf) {
  // PNG IHDR width & height at byte offsets 16 and 20
  if (buf.length >= 24 && buf[0] === 0x89 && buf[1] === 0x50) {
    return { width: buf.readUInt32BE(16), height: buf.readUInt32BE(20) };
  }
  return { width: 1800, height: 1050 };
}

// Inline markdown-lite parser supporting **bold** and `code`
function renderRuns(text, baseOpts = {}) {
  const parts = String(text || '').split(/(\*\*[^*]+\*\*|`[^`]+`)/g);
  return parts
    .filter((p) => p.length > 0)
    .map((part) => {
      let content = part;
      let bold = Boolean(baseOpts.bold);
      let italic = Boolean(baseOpts.italic);
      let color = baseOpts.color || '';
      let size = baseOpts.size || '';
      let font = baseOpts.font || 'Segoe UI';
      let shd = '';

      if (part.startsWith('**') && part.endsWith('**')) {
        content = part.slice(2, -2);
        bold = true;
      } else if (part.startsWith('`') && part.endsWith('`')) {
        content = part.slice(1, -1);
        font = 'Consolas';
        color = color || '1E3A8A';
        size = size || '19';
        shd = '<w:shd w:val="clear" w:color="auto" w:fill="EEF2FF"/>';
      }

      const rPr = [
        `<w:rFonts w:ascii="${font}" w:hAnsi="${font}" w:cs="${font}"/>`,
        bold ? '<w:b/>' : '',
        italic ? '<w:i/>' : '',
        color ? `<w:color w:val="${color}"/>` : '',
        size ? `<w:sz w:val="${size}"/><w:szCs w:val="${size}"/>` : '',
        shd
      ].join('');

      return `<w:r><w:rPr>${rPr}</w:rPr><w:t xml:space="preserve">${esc(content)}</w:t></w:r>`;
    })
    .join('');
}

class DocxBuilder {
  constructor() {
    this.body = [];
    this.images = []; // { rId, fileName, buf, widthPx, heightPx }
    this.nextImgIdx = 1;
    this.nextDocPrId = 100;
  }

  raw(xml) {
    this.body.push(xml);
  }

  pageBreak() {
    this.body.push('<w:p><w:r><w:br w:type="page"/></w:r></w:p>');
  }

  h1(title, pageBreakBefore = false) {
    const pbb = pageBreakBefore ? '<w:pageBreakBefore/>' : '';
    this.body.push(
      `<w:p><w:pPr><w:pStyle w:val="Heading1"/>${pbb}<w:keepNext/>` +
      `<w:pBdr><w:bottom w:val="single" w:sz="8" w:space="4" w:color="3B5BDB"/></w:pBdr>` +
      `<w:spacing w:before="280" w:after="140"/></w:pPr>` +
      `${renderRuns(title, { bold: true, color: '1E293B', size: '32' })}</w:p>`
    );
  }

  h2(title) {
    this.body.push(
      `<w:p><w:pPr><w:pStyle w:val="Heading2"/><w:keepNext/>` +
      `<w:spacing w:before="220" w:after="90"/></w:pPr>` +
      `${renderRuns(title, { bold: true, color: '3B5BDB', size: '25' })}</w:p>`
    );
  }

  h3(title) {
    this.body.push(
      `<w:p><w:pPr><w:pStyle w:val="Heading3"/><w:keepNext/>` +
      `<w:spacing w:before="150" w:after="60"/></w:pPr>` +
      `${renderRuns(title, { bold: true, color: '0CA678', size: '22' })}</w:p>`
    );
  }

  p(text, opts = {}) {
    const align = opts.align ? `<w:jc w:val="${opts.align}"/>` : '';
    const after = opts.spaceAfter !== undefined ? opts.spaceAfter : 110;
    const before = opts.spaceBefore !== undefined ? opts.spaceBefore : 0;
    const keepNext = opts.keepNext ? '<w:keepNext/>' : '';
    this.body.push(
      `<w:p><w:pPr>${align}${keepNext}<w:spacing w:before="${before}" w:after="${after}" w:line="276" w:lineRule="auto"/></w:pPr>` +
      `${renderRuns(text, { size: opts.size || '20', color: opts.color || '1E293B', bold: opts.bold, italic: opts.italic })}</w:p>`
    );
  }

  bullets(items) {
    for (const item of items) {
      this.body.push(
        `<w:p><w:pPr><w:ind w:left="420" w:hanging="220"/>` +
        `<w:spacing w:before="20" w:after="70" w:line="268" w:lineRule="auto"/></w:pPr>` +
        `<w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="20"/></w:rPr><w:t xml:space="preserve">•  </w:t></w:r>` +
        `${renderRuns(item, { size: '20', color: '1E293B' })}</w:p>`
      );
    }
  }

  numberedSteps(steps) {
    steps.forEach((step, idx) => {
      this.body.push(
        `<w:p><w:pPr><w:ind w:left="460" w:hanging="280"/>` +
        `<w:spacing w:before="25" w:after="75" w:line="268" w:lineRule="auto"/></w:pPr>` +
        `<w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="20"/></w:rPr><w:t xml:space="preserve">${idx + 1}.  </w:t></w:r>` +
        `${renderRuns(step, { size: '20', color: '1E293B' })}</w:p>`
      );
    });
  }

  callout(title, bodyText, accentHex = '3B5BDB', fillHex = 'EEF2FF') {
    const lines = String(bodyText || '').split('\n');
    const bodyParas = lines.map((line, idx) => {
      const after = idx === lines.length - 1 ? 0 : 45;
      return `<w:p><w:pPr><w:spacing w:before="0" w:after="${after}" w:line="260" w:lineRule="auto"/></w:pPr>${renderRuns(line, { color: '1E293B', size: '19' })}</w:p>`;
    }).join('');
    this.body.push(
      `<w:tbl><w:tblPr>` +
      `<w:tblW w:w="9360" w:type="dxa"/>` +
      `<w:tblBorders>` +
      `<w:top w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>` +
      `<w:bottom w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>` +
      `<w:right w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>` +
      `<w:left w:val="single" w:sz="24" w:space="0" w:color="${accentHex}"/>` +
      `</w:tblBorders>` +
      `<w:tblCellMar><w:top w:w="120" w:type="dxa"/><w:bottom w:w="120" w:type="dxa"/><w:left w:w="180" w:type="dxa"/><w:right w:w="160" w:type="dxa"/></w:tblCellMar>` +
      `</w:tblPr><w:tr><w:tc><w:tcPr><w:tcW w:w="9360" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="${fillHex}"/></w:tcPr>` +
      `<w:p><w:pPr><w:spacing w:before="0" w:after="50"/></w:pPr>${renderRuns(title, { bold: true, color: accentHex, size: '20' })}</w:p>` +
      `${bodyParas}` +
      `</w:tc></w:tr></w:tbl>` +
      `<w:p><w:pPr><w:spacing w:before="0" w:after="80"/></w:pPr></w:p>`
    );
  }

  table(headers, rows, colWidthsDxa = null) {
    const totalW = 9360;
    const widths = colWidthsDxa || headers.map(() => Math.floor(totalW / headers.length));
    const gridCols = widths.map((w) => `<w:gridCol w:w="${w}"/>`).join('');

    const headerCells = headers.map((h, i) =>
      `<w:tc><w:tcPr><w:tcW w:w="${widths[i]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="3B5BDB"/><w:vAlign w:val="center"/></w:tcPr>` +
      `<w:p><w:pPr><w:spacing w:before="0" w:after="0"/></w:pPr>${renderRuns(h, { bold: true, color: 'FFFFFF', size: '19' })}</w:p></w:tc>`
    ).join('');

    const bodyRows = rows.map((row, rIdx) => {
      const fill = rIdx % 2 === 1 ? 'F8FAFC' : 'FFFFFF';
      const cells = row.map((cell, cIdx) =>
        `<w:tc><w:tcPr><w:tcW w:w="${widths[cIdx]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="${fill}"/><w:vAlign w:val="center"/></w:tcPr>` +
        `<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="250" w:lineRule="auto"/></w:pPr>${renderRuns(cell, { color: '1E293B', size: '18' })}</w:p></w:tc>`
      ).join('');
      return `<w:tr><w:trPr><w:cantSplit/></w:trPr>${cells}</w:tr>`;
    }).join('');

    this.body.push(
      `<w:tbl><w:tblPr>` +
      `<w:tblW w:w="${totalW}" w:type="dxa"/>` +
      `<w:tblBorders>` +
      `<w:top w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>` +
      `<w:bottom w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>` +
      `<w:left w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>` +
      `<w:right w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>` +
      `<w:insideH w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>` +
      `<w:insideV w:val="single" w:sz="4" w:space="0" w:color="E2E8F0"/>` +
      `</w:tblBorders>` +
      `<w:tblCellMar><w:top w:w="90" w:type="dxa"/><w:bottom w:w="90" w:type="dxa"/><w:left w:w="130" w:type="dxa"/><w:right w:w="130" w:type="dxa"/></w:tblCellMar>` +
      `</w:tblPr><w:tblGrid>${gridCols}</w:tblGrid>` +
      `<w:tr><w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>${headerCells}</w:tr>` +
      `${bodyRows}</w:tbl>` +
      `<w:p><w:pPr><w:spacing w:before="0" w:after="100"/></w:pPr></w:p>`
    );
  }

  figure(pngFileName, captionText, widthInches = 6.45) {
    const fullPath = path.join(IMAGES_DIR, pngFileName);
    if (!fs.existsSync(fullPath)) {
      throw new Error(`Missing visual plate: ${fullPath}. Run node docs/render_manual_images.js first.`);
    }
    const buf = fs.readFileSync(fullPath);
    const { width, height } = readPngSize(buf);
    const imgIdx = this.nextImgIdx++;
    const rId = `rIdImg${imgIdx}`;
    const mediaName = `image${imgIdx}.png`;
    this.images.push({ rId, mediaName, buf });

    const cx = Math.round(widthInches * 914400);
    const cy = Math.round(cx * (height / width));
    const docPrId = this.nextDocPrId++;

    const drawingXml =
      `<w:p><w:pPr><w:jc w:val="center"/><w:keepNext/><w:spacing w:before="100" w:after="60"/></w:pPr>` +
      `<w:r><w:drawing>` +
      `<wp:inline distT="0" distB="0" distL="0" distR="0">` +
      `<wp:extent cx="${cx}" cy="${cy}"/>` +
      `<wp:effectExtent l="0" t="0" r="0" b="0"/>` +
      `<wp:docPr id="${docPrId}" name="${esc(pngFileName)}" descr="${esc(captionText)}"/>` +
      `<wp:cNvGraphicFramePr><a:graphicFrameLocks xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" noChangeAspect="1"/></wp:cNvGraphicFramePr>` +
      `<a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">` +
      `<a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">` +
      `<pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">` +
      `<pic:nvPicPr><pic:cNvPr id="${docPrId + 1000}" name="${esc(mediaName)}"/><pic:cNvPicPr/></pic:nvPicPr>` +
      `<pic:blipFill><a:blip r:embed="${rId}"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>` +
      `<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="${cx}" cy="${cy}"/></a:xfrm>` +
      `<a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr>` +
      `</pic:pic></a:graphicData></a:graphic></wp:inline>` +
      `</w:drawing></w:r></w:p>`;

    this.body.push(drawingXml);
    this.p(captionText, { align: 'center', italic: true, size: '18', color: '475569', spaceAfter: 160 });
  }

  buildBuffer() {
    const contentTypes = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="png" ContentType="image/png"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
  <Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/>
  <Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>
</Types>`;

    const rootRels = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>`;

    const imgRels = this.images.map(
      (img) => `  <Relationship Id="${img.rId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/${img.mediaName}"/>`
    ).join('\n');

    const docRels = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rIdHeader1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/>
  <Relationship Id="rIdFooter1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>
${imgRels}
</Relationships>`;

    const stylesXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault><w:rPr>
      <w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI" w:cs="Segoe UI"/>
      <w:color w:val="1E293B"/>
      <w:sz w:val="20"/><w:szCs w:val="20"/>
    </w:rPr></w:rPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/>
    <w:pPr><w:outlineLvl w:val="0"/></w:pPr>
    <w:rPr><w:b/><w:color w:val="1E293B"/><w:sz w:val="32"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading2">
    <w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/>
    <w:pPr><w:outlineLvl w:val="1"/></w:pPr>
    <w:rPr><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="25"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading3">
    <w:name w:val="heading 3"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/>
    <w:pPr><w:outlineLvl w:val="2"/></w:pPr>
    <w:rPr><w:b/><w:color w:val="0CA678"/><w:sz w:val="22"/></w:rPr>
  </w:style>
</w:styles>`;

    const headerXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:p><w:pPr><w:jc w:val="right"/><w:pBdr><w:bottom w:val="single" w:sz="4" w:space="4" w:color="E2E8F0"/></w:pBdr></w:pPr>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:color w:val="64748B"/><w:sz w:val="16"/></w:rPr>
      <w:t>DayPulse — Product Design Document &amp; User Manual (v${DOC_VERSION}) · Primary Developer: Osman Sameer Mohammed (@osman-sameer)</w:t>
    </w:r>
  </w:p>
</w:hdr>`;

    const footerXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:p><w:pPr><w:jc w:val="center"/><w:pBdr><w:top w:val="single" w:sz="4" w:space="4" w:color="E2E8F0"/></w:pBdr></w:pPr>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:color w:val="64748B"/><w:sz w:val="16"/></w:rPr><w:t xml:space="preserve">DayPulse Android &amp; Personal Cloud  •  Page </w:t></w:r>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="16"/></w:rPr><w:fldChar w:fldCharType="begin"/></w:r>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="16"/></w:rPr><w:instrText xml:space="preserve"> PAGE </w:instrText></w:r>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="16"/></w:rPr><w:fldChar w:fldCharType="end"/></w:r>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:color w:val="64748B"/><w:sz w:val="16"/></w:rPr><w:t xml:space="preserve"> of </w:t></w:r>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="16"/></w:rPr><w:fldChar w:fldCharType="begin"/></w:r>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="16"/></w:rPr><w:instrText xml:space="preserve"> NUMPAGES </w:instrText></w:r>
    <w:r><w:rPr><w:rFonts w:ascii="Segoe UI" w:hAnsi="Segoe UI"/><w:b/><w:color w:val="3B5BDB"/><w:sz w:val="16"/></w:rPr><w:fldChar w:fldCharType="end"/></w:r>
  </w:p>
</w:ftr>`;

    const documentXml = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
            xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
            xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
            xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
  <w:body>
    ${this.body.join('\n    ')}
    <w:sectPr>
      <w:headerReference w:type="default" r:id="rIdHeader1"/>
      <w:footerReference w:type="default" r:id="rIdFooter1"/>
      <w:titlePg/>
      <w:pgSz w:w="12240" w:h="15840"/>
      <w:pgMar w:top="1080" w:right="1440" w:bottom="1080" w:left="1440" w:header="540" w:footer="540" w:gutter="0"/>
    </w:sectPr>
  </w:body>
</w:document>`;

    const entries = [
      { name: '[Content_Types].xml', data: contentTypes },
      { name: '_rels/.rels', data: rootRels },
      { name: 'word/_rels/document.xml.rels', data: docRels },
      { name: 'word/styles.xml', data: stylesXml },
      { name: 'word/header1.xml', data: headerXml },
      { name: 'word/footer1.xml', data: footerXml },
      { name: 'word/document.xml', data: documentXml },
      ...this.images.map((img) => ({
        name: `word/media/${img.mediaName}`,
        data: img.buf,
        compress: false
      }))
    ];

    return buildZip(entries);
  }
}

// --- Build Full DayPulse Product Design Document & User Manual ---

function generateManual() {
  const doc = new DocxBuilder();

  // ==================== COVER PAGE ====================
  doc.raw(
    `<w:tbl><w:tblPr><w:tblW w:w="9360" w:type="dxa"/>` +
    `<w:tblCellMar><w:top w:w="420" w:bottom="420" w:left="360" w:right="360" w:type="dxa"/></w:tblCellMar>` +
    `</w:tblPr><w:tr><w:tc><w:tcPr><w:tcW w:w="9360" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="1E293B"/></w:tcPr>` +
    `<w:p><w:pPr><w:spacing w:before="0" w:after="100"/></w:pPr>${renderRuns('ANDROID PRODUCTIVITY  •  E2EE MESSAGING  •  PERSONAL CLOUD', { bold: true, color: '38BDF8', size: '18' })}</w:p>` +
    `<w:p><w:pPr><w:spacing w:before="60" w:after="120"/></w:pPr>${renderRuns('DayPulse', { bold: true, color: 'FFFFFF', size: '72' })}</w:p>` +
    `<w:p><w:pPr><w:spacing w:before="0" w:after="80"/></w:pPr>${renderRuns('Product Design Document & Complete User Manual', { bold: true, color: 'E2E8F0', size: '30' })}</w:p>` +
    `<w:p><w:pPr><w:spacing w:before="0" w:after="80"/></w:pPr>${renderRuns('Primary Developer: Osman Sameer Mohammed (@osman-sameer)', { bold: true, color: '38BDF8', size: '22' })}</w:p>` +
    `<w:p><w:pPr><w:spacing w:before="0" w:after="0"/></w:pPr>${renderRuns('Visual UI walkthrough, UX design strategy, widget reference, E2EE Wi-Fi/Bluetooth messaging & calling guide, and self-hosted PC Personal Cloud handbook.', { color: '94A3B8', size: '20' })}</w:p>` +
    `</w:tc></w:tr></w:tbl>`
  );

  doc.p('', { spaceAfter: 240 });

  doc.table(
    ['Document Property', 'Details'],
    [
      ['**Product Name**', 'DayPulse (`com.daypulse.app`) + DayPulse Personal Cloud Relay Server'],
      ['**Primary Developer**', 'Osman Sameer Mohammed (`@osman-sameer` · https://github.com/osman-sameer/DayPulse)'],
      ['**Document Version**', `Version ${DOC_VERSION} (${DOC_DATE})`],
      ['**Platform & Stack**', 'Android 8.0–15 (API 26–35) · Kotlin · Jetpack Compose · Jetpack Glance · Room DB v11 · Node.js v1.3 + Mobile Web App (PWA / Web Crypto / IndexedDB)'],
      ['**Deliverables**', 'Signed Release APK (`Final/DayPulse.apk`), PC Server (`DayPulseServer/`), Living PDD & Manual'],
      ['**Audience**', 'End Users, Product Designers, Testers, and Maintainers']
    ],
    [2800, 6560]
  );

  doc.callout(
    'Living Document Maintenance Note',
    'This manual is designed to grow alongside DayPulse. Whenever a new screen, widget, transport, or setting is added, update `docs/render_manual_images.js` and `docs/build_product_manual.js`, then run both scripts to refresh all embedded UI figures and regenerate this Word document.',
    '0CA678',
    'ECFDF5'
  );

  doc.h2('Revision History');
  doc.table(
    ['Version', 'Date', 'Summary of Major Additions'],
    [
      ['**1.0**', 'Initial Release', 'Calendar landing page, Today task tracking, Simple & Complex task categories, Labels, Multi-Reminders, 3 Glance Home Screen Widgets, Custom 3-Color Themes, Display Photo, Daily Summary Notification, Rich-Text Notes & Animated `+` Speed-Dial FAB.'],
      ['**1.5**', 'Messaging & Calls', 'Local Accounts, Wi-Fi LAN & Bluetooth Mesh Discovery, E2EE (ECDH P-256 + AES-256-GCM), Unified Attachments (Photos, Videos, Docs, Tasks, Notes, Reminders), Built-In Media Viewers, Voice Notes, Clear Chat, VIP Auto-Add Reminders, Wi-Fi/BT Voice Calling, Video Calling & H.264 Screen Sharing.'],
      ['**2.0**', DOC_DATE, 'Unified Chat Settings, Light/Dark & Custom Chat Wallpapers, Mutual-Consent VIP Wallpaper Sync, Zero-Server E2EE Group Chats (2+ Friends), Self-Hosted PC Personal Cloud Server (`DayPulseServer`), Tailscale 4G/5G Remote Access, Silent Windows Auto-Start & Future Cloudflare Custom Domain Readiness.'],
      ['**2.1**', DOC_DATE, 'Added Zero-Knowledge Real-Time WebSocket Call Relay (`/api/call-stream`) in `DayPulseServer` and Android `CloudCallTunnel`, enabling full E2EE **Voice Calling, Video Calling, and Live Screen Sharing over 4G/5G Mobile Data** (non-Wi-Fi, non-Bluetooth mode) with automatic 3-tier routing (`Wi-Fi LAN -> PC Cloud -> Bluetooth`).'],
      ['**2.2**', DOC_DATE, 'Redesigned funky multi-feature Chat-Pulse adaptive app icon (+ Android 13+ monochrome & notification icon), upgraded rich notification popups (`DayPulseNotificationHelper`) with sender avatar badges, content-type pills, photo previews, and `↗ Sent` / `↙ Received` bubble distinctions, and implemented Battery-Smart Adaptive Nearby Discovery (~85–90% lower idle radio drain).'],
      ['**2.3**', DOC_DATE, 'Added separate notification channels & distinct built-in sounds for **Chats** (`DayPulse Chat Pop`) vs. **Activities** (`DayPulse Calm Bell` for task reminders, daily summary, shared tasks/notes/reminders), plus **Use Android Notification Sound / Ringtone** toggles, native Android sound pickers, and live preview buttons in both App Settings and Chat Settings.'],
      ['**2.4**', DOC_DATE, 'Added **Tap-to-Edit Chat Text Messages** (5-minute edit window, exceeding 3-minute minimum) for both 1-on-1 and Group chats with live remaining-time banner, E2EE in-transit edit sync (`CHAT_EDIT` / `GROUP_MESSAGE_EDIT`), `Edited` timestamp badge, and lossless Room DB `MIGRATION_8_9` (`version = 9`).'],
      ['**2.5**', DOC_DATE, 'Added **Location Marker Sharing**, **Active Live Location Sharing** (`15m / 30m / 1h` real-time E2EE GPS updates via `LIVE_LOCATION_UPDATE`), and a **Collaborative Group Trip Planner Map** (`TripPlannerMapScreen`) powered by a zero-API-key Compose OpenStreetMap canvas with route polylines, Haversine distance, live member GPS pins, external navigation handoff, and lossless Room DB `MIGRATION_9_10` (`version = 10`).'],
      ['**2.6**', DOC_DATE, 'Added **Place & Address Search** (`PlaceSearchHelper`) to both the Group Trip Planner Map and Location Marker picker — combining Android\'s native Google Geocoder, Photon POI autocomplete, OpenStreetMap Nominatim, **Google Maps share link resolution** (`maps.app.goo.gl`, `/maps/place/...`, `!3d/!4d`), **automatic reverse geocoding** when tapping any spot on the map, auto-suggested stop categories, and street addresses on every Trip Stop card.'],
      ['**2.7**', DOC_DATE, 'Upgraded the Group Trip Planner Map into a **full collaborative itinerary workspace**: any group member can tap any map marker or stop card (`TripStopDetailDialog`) to edit **Trip Overview Notes**, reorder stops (`↑ / ↓`), configure **Day + Clock Time Schedules**, post multi-author **Spot Notes**, attach clickable **Web/Booking/Menu Links**, and attach **Spot Photos/Media** (`TripMediaStorage`, up to 4 per spot with full-screen zoom and automatic E2EE sync across all group members).'],
      ['**2.8**', DOC_DATE, 'Launched the **DayPulse Mobile Web App (PWA)** hosted directly inside `DayPulseServer` v1.2 (`public/`) for iPhone, iPad, and desktop browsers via **Tailscale Funnel HTTPS** (`https://your-pc.tailnet.ts.net`) — featuring all 4 tabs (Calendar, Today, E2EE Chat & Groups, Settings), `+` Speed-Dial FAB, offline IndexedDB storage, byte-for-byte Android-compatible **Web Crypto E2EE** (`ECDH P-256 + HKDF-SHA256 + AES-256-GCM + DPE1`), Collaborative Group Trip Planner Maps with Place Search proxy, and automatic public lockdown of the PC Admin Dashboard (`/admin` restricted to localhost or passcode).'],
      ['**2.9**', DOC_DATE, 'Upgraded `DayPulseServer` to **v1.3.0** with a localhost-only **Admin Control & Live Performance Monitoring Console** (`admin-dashboard.html`): instant **Kick** (SSE + Call WebSocket disconnect), persistent **Ban / Unban** (`data/banned.json` returning `403 Forbidden` & hiding from `@Find`), 1-click **Passcode Rotation** (with optional global session disconnect), **Clear Queue / Purge Orphan Media**, and 3-second auto-refreshing telemetry (RAM, CPU %, Event Loop lag, Avg/p95 API latency, throughput sparkline, bandwidth, `401`/`403` security watch, and live 60-event Audit Log).'],
      ['**2.10**', DOC_DATE, 'Fixed calling audio routing with **Bluetooth & Wired Headphones** (`LocalVoiceCallEngine.kt`): implemented headset-priority communication routing (`BLE LE Audio -> Bluetooth HFP SCO -> USB/Wired Headset -> Earpiece`), added `AudioFocusRequest` (`USAGE_VOICE_COMMUNICATION`) and mid-call `AudioDeviceCallback` hot-plug switching, switched `AudioTrack` to standard resampled mixing (`PERFORMANCE_MODE_NONE`) for Bluetooth SCO reliability, persisted fresh E2EE call public keys on `CALL_OFFER`/`CALL_ACCEPT`, and surfaced live audio route indicators (`BT Audio` / `Headset` / `Speaker`) on `VoiceCallOverlay`.'],
      ['**2.11**', DOC_DATE, 'Refreshed Chat-first navigation & clean Messaging UX: moved the **Chat** tab to the leftmost position as the default **landing page** (`Chat | Calendar | Today | Settings`), rebuilt `MessagesScreen` with a compact profile header and 3 clean internal tabs (**Chats** | **Groups** | **Discover** housing `Scan`, `Connect IP`, `@Find`, Nearby DayPulse Users, and Requests), decluttered contact tiles by removing the VIP star and reminder bell from tiles, and moved both the **Reminder Bell (`🔔`)** and **VIP Star (`★`)** cleanly into the individual `ChatThreadScreen` header.'],
      ['**2.12**', DOC_DATE, 'Synced the **Mobile Web App (PWA)** (`DayPulseServer/public/app.js`, `styles.css`, `sw.js` cache `v2`) to match Android\'s clean Chat-first layout: **Chat** as the leftmost landing tab (`Chat | Calendar | Today | Settings`), compact profile-avatar header, 3 segmented internal tabs (**Chats** | **Groups** | **Discover** with `Scan Server`, `@Find`, Cloud Reachability, Friend Requests & DayPulse Users list), decluttered contact tiles, and **🔔 Reminder Bell** + **★ VIP Star** (plus inline VIP invite banner) cleanly inside each individual chat header.'],
      ['**2.13**', DOC_DATE, 'Added **Copy, Paste & Multi-Target Message Forwarding** across both **Android** (`ChatThreadScreen.kt`, `GroupChatThreadScreen.kt`) and **Mobile Web App PWA** (`DayPulseServer/public/app.js`, `sw.js` `v3`) for both 1-on-1 and Group chats: tap or long-press any text bubble to **Copy Text** to system clipboard, **Forward** (with multi-select picker and search across all contacts and groups, formatted as `↪ Forwarded:`), or **Edit** within the 5-minute window, plus native text selection in PWA bubbles.'],
      ['**2.14**', DOC_DATE, 'Added optional **Main App Lock** (in Main Settings) and **Individual Chat Lock** (in Chat Settings), **OFF by default** with zero idle performance overhead: **Android BiometricPrompt (Fingerprint / Face) + salted PBKDF2-SHA256 4–6 digit backup PIN** (`AppLockManager.kt`, `AppLockOverlay.kt`, configurable auto-lock timer `Immediate / 1 min / 5 min`, incoming calls unaffected, locked notification preview masking in `DayPulseNotificationHelper.kt`) and **PIN-only Web Crypto PBKDF2-SHA256 lock** on the Mobile Web App PWA (`store.js`, `crypto.js`, `app.js`, `sw.js` `v4`).'],
      ['**2.15**', DOC_DATE, 'Added reciprocal **Last Seen / Last Active** presence (`GET /api/presence`, `PRIVACY_PREF`, Room DB `MIGRATION_10_11` `version = 11`) and **Color-Coded Sent (`✓` white), Delivered (`✓✓` amber), and Read (`✓✓` cyan) Ticks** with reciprocal **Message Read Receipts** (`DELIVERY_RECEIPT`, `READ_RECEIPT`) across Android, `DayPulseServer`, and Web App PWA (`sw.js` `v5`): turning off Last Seen hides your active time and prevents seeing others\'; turning off Read Receipts restricts ticks to Sent & Delivered both ways.'],
      ['**2.16**', DOC_DATE, 'Initialized local & remote Git repository (`https://github.com/osman-sameer/DayPulse`), added Primary Developer attribution (**Osman Sameer Mohammed**, `@osman-sameer`) across all source files and documentation, created root `README.md` & `.gitignore`, and sanitized example passcodes/hostnames in public documentation.'],
      ['**2.17**', DOC_DATE, 'Added production **Docker & AWS Deployment Kit** (`DayPulseServer/Dockerfile`, `docker-compose.yml`, `Caddyfile`, `.dockerignore`, `.env.example`, `DEPLOY_DOCKER_AWS.md`, and unauthenticated `GET /api/ping` healthcheck) plus **Android Automatic Primary ↔ Backup Server Failover** (`backupServerUrl` in `CloudRelayConfig`, automatic failover & 60s primary-recovery probe in `CloudRelayTransport.kt`, **Test Primary / Test Backup** buttons in Chat Settings, and live `Cloud (Backup)` status badge).'],
      ['**2.18**', DOC_DATE, 'Added **Smart Notification Tray Auto-Dismissal & Foreground Chat-Tile Popups** (`DayPulseNotificationHelper`, `LocalMessagingManager`, `MessagesScreen`, `MainActivity`): tagged chat/group tray notifications automatically disappear the moment a chat is viewed or when you open/return to DayPulse; while the app is open in the foreground, incoming messages pop cleanly with a **`NEW` badge + live preview pill directly on the chat/group tile** (plus a tappable top in-app banner when on another tab or thread) instead of cluttering Android\'s system tray. Also fixed **Web App ↔ Android E2EE media attachment interop** (PDFs & files now preserve exact filenames and MIME types in both directions).'],
      ['**2.19**', DOC_DATE, 'Split the **Today** tab on both **Android** (`TodayTasksScreen.kt`, `MainActivity.kt`) and the **Mobile Web App PWA** (`app.js`, `sw.js` `v7`) into a clean segmented **Today\'s Tasks | All Notes** switcher — letting users browse, search, filter by label, pin/unpin, delete, and open all saved rich-text notes directly from the Today tab without navigating through New Note first.'],
      ['**2.20**', DOC_DATE, 'Added out-of-the-box **Animated GIF & Sticker Support** across **Android** (`RichMediaChatInputField` with `BasicTextField(state)` + `Modifier.contentReceiver`, `GifAndStickerHelper`, animated `ImageDecoder`/`AnimatedImageDrawable` playback for both `.gif` & animated `.webp` stickers), **`DayPulseServer`** (`GET /api/gif-fetch` SSRF-hardened Tenor/Giphy/GIF resolver), and **Mobile Web App PWA** (`app.js`, `sw.js` `v8` clipboard/keyboard paste, automatic GIF URL conversion, transparent borderless sticker rendering, and a built-in **😊 24-Sticker Quick Tray** on both platforms).']
    ],
    [1100, 1700, 6560]
  );

  // ==================== SECTION 1: OVERVIEW & UX STRATEGY ====================
  doc.h1('1. Product Vision, Architecture & UX Design Strategy', true);
  doc.p(
    '**DayPulse** combines an offline-first personal habit/task tracker and rich-text notebook with a private, zero-knowledge peer-to-peer messaging and calling platform. Every productivity workflow works with **zero internet required**, while social features seamlessly route encrypted traffic across **Direct Wi-Fi LAN**, your own **PC Personal Cloud Server (via Tailscale or custom domain)**, and **Local Bluetooth**.'
  );

  doc.figure(
    '01_overview_architecture.png',
    'Figure 1 — DayPulse Product Ecosystem and 3-Tier End-to-End Encrypted Hybrid Transport Architecture.'
  );

  doc.h2('1.1 Core UI/UX Design Principles');
  doc.bullets([
    '**Right-Sized Controls per Task Category:** Lightweight habits (**Simple Tasks** like taking medication or calling a friend) use a clean one-tap **Done / Not Done** toggle and multi-reminders, while focus work (**Complex Tasks**) reveals progress bars, **Productive Time**, **Idle Time**, and **Focus %**.',
    '**4-Tab Chat-First Focus + Universal "+" Speed-Dial:** Bottom navigation leads with **Chat** (landing page with internal **Chats | Groups | Discover** tabs), followed by **Calendar**, **Today**, and **Settings**, while an animated **`+` Floating Action Button** gives one-tap access to **New Note** and **New Task** from every primary screen.',
    '**Cross-Surface Consistency:** Semantic colors, label pills, task toggles, and user-created themes stay visually synchronized across the Compose app, all **3 Android Home Screen Widgets**, and reminder notifications.',
    '**Zero-Knowledge Privacy by Default:** All 1-on-1 messages, group chats, voice notes, photos, videos, documents, calls, and VIP wallpapers are encrypted on-device with **ECDH P-256 + AES-256-GCM** before leaving the phone.'
  ]);

  doc.h2('1.2 Semantic Color System');
  doc.table(
    ['Semantic Role', 'Light Mode', 'Dark Mode', 'UI Meaning Across App & Widgets'],
    [
      ['**Primary (Indigo)**', '`#3B5BDB`', '`#748FFC`', 'Primary actions, active nav pill, scheduled calendar dots, Focus % badge'],
      ['**Productive / Active (Teal)**', '`#0CA678`', '`#38D9A9`', 'Running Complex tasks, Productive Time chip, Resume button, PC Cloud Online'],
      ['**Idle / Paused (Amber)**', '`#F59F00`', '`#FFD43B`', 'Paused tasks, Idle Time accrual, VIP badges, active-day calendar dots'],
      ['**Completed (Forest Green)**', '`#2B8A3E`', '`#2B8A3E`', 'Completed Simple tasks, 100% progress bar, completed-day calendar dots'],
      ['**Destructive (Rose)**', '`#E03131`', '`#E03131`', 'Delete task, Clear Chat, End Call, Sign Out confirmations']
    ],
    [2200, 1300, 1300, 4560]
  );

  // ==================== SECTION 2: CALENDAR & FAB ====================
  doc.h1('2. Calendar Tab & Universal "+" Speed-Dial', true);
  doc.p(
    '**Tab 2: Calendar** gives you a bird\'s-eye view of your month, displays your personalized profile photo in the header (also accessible on the Chat landing tab), and lists every task scheduled for the selected date.'
  );

  doc.figure(
    '02_calendar_and_fab.png',
    'Figure 2 — Tab 2 (Calendar Screen) and the Animated "+" Speed-Dial Menu for New Note & New Task.'
  );

  doc.h2('2.1 How to Use the Calendar Tab');
  doc.numberedSteps([
    '**Inspect or Change Your Display Photo (Pin 1):** Tap your avatar at the top-right to upload an image from your gallery, snap a new photo with the camera, or remove it.',
    '**Navigate Any Date (Pin 2):** Tap any day in the monthly grid to preview its tasks below. Status dots indicate **Scheduled** (Blue), **Active/In-Progress** (Amber), and **All Completed** (Green).',
    '**Quick-Act on Daily Agenda Cards (Pin 3):** Toggle Simple tasks done with one tap directly from the agenda, or tap **Track Live →** on Complex tasks to jump into Today\'s focus controls.',
    '**Create Notes or Tasks From Anywhere (Pins 4 & 5):** Tap the floating **`+`** button on any tab. It rotates `45°` with spring physics and reveals two quick actions: **New Note** (pencil icon) and **New Task** (pre-filled with your selected date).'
  ]);

  // ==================== SECTION 3: TODAY'S TASKS ====================
  doc.h1('3. Daily Execution: Today\'s Tasks & All Notes Tab', true);
  doc.p(
    '**Tab 3: Today** features a clean segmented switcher splitting **Today\'s Tasks** (live habit checklists & timed focus sessions) and **All Notes** (your entire library of saved rich-text notes), available identically on both Android and the Mobile Web App PWA.'
  );

  doc.figure(
    '03_today_tasks.png',
    'Figure 3 — Tab 3 (Today): Segmented Today\'s Tasks | All Notes Switcher, Hero Progress Summary, Label Filtering, Simple Checklists, and Complex Focus Tracking.'
  );

  doc.h2('3.1 Simple Tasks vs. Complex Tasks');
  doc.table(
    ['Attribute', 'Simple Tasks', 'Complex Tasks'],
    [
      ['**Best For**', 'Taking medication, calling a friend, appointments, quick errands', 'Deep work sprints, studying, coding, workouts, multi-hour projects'],
      ['**Primary Control**', 'Single full-width **Mark as Done / Completed** button (tap again to undo)', '**Start / Idle (Pause) / Resume / End** live controls + **Restart**'],
      ['**Time Tracking**', 'Scheduled time only (no distracting timers)', 'Live **Productive Time**, automatic **Idle Time** while paused, **Focus %**, plus **Log Time** manual editor'],
      ['**Reminders**', '1 to many customizable reminder times with **Mark Done** notification action', 'Optional start/check-in reminders'],
      ['**Dedicated Widget**', 'Individual Simple Task Widget (`2 × 2`)', 'Individual Complex Task Widget (`4 × 2`)']
    ],
    [1800, 3780, 3780]
  );

  doc.h2('3.2 Organizing With Labels & Grouping');
  doc.bullets([
    '**Starter & Custom Labels:** Group similar tasks under `Health`, `Work`, `Groceries / Errands`, `Personal`, `Fitness`, `Study`, or create unlimited custom labels with distinct color dots.',
    '**Filter & View Modes:** Tap any horizontal label chip to narrow Today\'s view, and toggle between **Grouped** (collapsible sections per label) and **List** (flat chronological order).',
    '**Focus Efficiency Formula:** `Focus % = Productive Time / (Productive Time + Idle Time)`. Every pause automatically counts toward Idle Time until you tap **Resume** or **End**.'
  ]);

  doc.h2('3.3 All Saved Notes Split View (`Today\'s Tasks | All Notes`)');
  doc.bullets([
    '**Instant Access Without Extra Navigation:** Switch the top segmented control on the Today tab to **All Notes** to view every saved rich-text note (pinned notes first, newest updated first) with live count badges on both segments.',
    '**Search, Filter & Rich Previews:** Filter notes by keyword (title, body, or label) or tap any label chip, inspect formatted rich-text previews (bold, highlights, checklists, quotes), **Pin/Unpin**, **Delete**, tap **`+ New Note`**, or tap any card to jump straight into the **Rich-Text Note Editor**.'
  ]);

  // ==================== SECTION 4: ADD TASK & RICH TEXT NOTES ====================
  doc.h1('4. Creating Tasks, Multi-Reminders & Rich-Text Notes', true);
  doc.p(
    'Both creation workflows open cleanly from the universal **`+` Speed-Dial FAB**, keeping your workspace uncluttered while providing deep customization when needed.'
  );

  doc.figure(
    '04_add_task_and_notes.png',
    'Figure 4 — Adaptive Task Creation Form (Simple/Complex, Multi-Reminders, Recurrence) and Rich-Text Note Editor.'
  );

  doc.h2('4.1 Creating a New Task (`+` → New Task)');
  doc.numberedSteps([
    '**Choose Category (Pin 1):** Toggle **Simple Task** or **Complex Task**. The time section adapts automatically between a single Scheduled Time (Simple) or a Start/End window with calculated duration (Complex).',
    '**Assign a Label & Description:** Pick an existing label chip or tap **+ New Label**, then enter your task title/description.',
    '**Configure Single or Multiple Reminders (Pin 2):** Flip Reminders **ON**, tap quick presets (`1×`, `2×`, `3×`), or tap **+ Add Time** to schedule exact Android alarms for every reminder.',
    '**Set Recurrence (Pin 3):** Choose **No Repeat** or **Repeat** (`Daily`, `Weekdays`, `Weekends`, custom `Mon–Sun` Weekly circles, or `Monthly`), pick a Color Tag, and tap **Save**.'
  ]);

  doc.h2('4.2 Rich-Text Notes (`+` → New Note)');
  doc.bullets([
    '**Full Formatting Toolbar (Pin 5):** Undo, Redo, **Bold**, *Italic*, Underline, Strikethrough, Yellow Highlight, **H1 / H2** headings, **6 inline text colors**, Bullet lists, Numbered lists, interactive **Checklists**, Block Quotes, and Clear Formatting.',
    '**Organization & Pinning (Pin 4):** Attach labels to notes, pin important notes to the top of your Notes library, and share any formatted note directly into a 1-on-1 or Group Chat.'
  ]);

  // ==================== SECTION 5: HOME SCREEN WIDGETS ====================
  doc.h1('5. Android Home Screen Widgets Suite (Jetpack Glance)', true);
  doc.p(
    'DayPulse ships with **three resizable Jetpack Glance Home Screen Widgets** that stay instantaneously synchronized with the main app, your active custom theme, and Day/Night mode.'
  );

  doc.figure(
    '05_home_screen_widgets.png',
    'Figure 5 — All Three DayPulse Android Home Screen Widgets Demonstrating Live Room Sync and Light/Night Theme Adaptation.'
  );

  doc.table(
    ['Widget', 'Default Size', 'Reconfigurable?', 'Controls & Best Use'],
    [
      ['**DayPulse Today\'s Tasks**', '`4 × 3`', 'Automatic (Today)', 'Scrollable list of all tasks today: Simple **Done** pills + Complex progress bars with side **Start/Pause, Resume, End** toggles and **+ Add** shortcut.'],
      ['**DayPulse Simple Task**', '`2 × 2`', 'Yes (Top-Right `⇄`)', 'Pin a single habit (e.g., daily meds) to your home screen with a large **Completed / Not Completed** toggle that tints mint green when done.'],
      ['**DayPulse Complex Task**', '`4 × 2`', 'Yes (Top-Right `⇄`)', 'Dedicated focus tracker for one task showing **Productive**, **Idle**, **Focus %**, progress bar, manual refresh `↻`, and side toggles.']
    ],
    [2200, 1200, 1500, 4460]
  );

  doc.h2('5.1 Adding & Rebinding Individual Widgets');
  doc.numberedSteps([
    'Long-press an empty space on your Android home screen → tap **Widgets** → expand **DayPulse**.',
    'Drag **DayPulse Simple Task** or **DayPulse Complex Task** onto your screen. A picker opens showing your existing tasks grouped by label (plus an **All Tasks** filter and **+ New** quick-create option).',
    'Tap any task to bind it immediately. To switch the pinned task later, tap the **`⇄` Switch Task** icon in the widget\'s top-right corner.'
  ]);

  doc.callout(
    'Battery-Smart 60-Second Refresh & Theme Sync',
    'When a Complex task is actively running or paused, DayPulse schedules a lightweight 60-second tick to keep widget progress current. The moment all tasks are idle or completed, periodic alarms cancel automatically for zero idle battery drain. Changing Day/Night mode or applying a custom theme in Settings immediately restyles all 3 widgets.',
    '3B5BDB',
    'EEF2FF'
  );

  // ==================== SECTION 6: CHAT HUB, VIP & GROUP CHATS ====================
  doc.h1('6. Private E2EE Messaging, Internal Tabs, VIP & Group Chats', true);
  doc.p(
    '**Tab 1: Chat (Landing Page)** opens straight into your clean E2EE messaging hub — no phone number, no third-party servers, and full compatibility across **Wi-Fi LAN**, **PC Personal Cloud (4G/5G)**, and **Bluetooth**. Three internal tabs (**Chats**, **Groups**, and **Discover**) keep conversations, group chats, and peer-discovery controls cleanly separated.'
  );

  doc.figure(
    '06_chat_hub_and_groups.png',
    'Figure 6 — Tab 1 (Chat Landing Page): Clean Profile Header, 3 Internal Tabs (Chats | Groups | Discover), Decluttered Contact Tiles, and Discovery Controls.'
  );

  doc.h2('6.1 Internal Chat Tabs & Connecting With Friends');
  doc.bullets([
    '**Chats Tab:** Displays your 1-on-1 conversations with clean contact tiles (avatar, live online dot, name, E2EE lock, unread count pill, and a single `⋮` manage menu). Tap any friend to open their thread.',
    '**Groups Tab:** Houses your E2EE Group Chats and the **`+ New Group`** button (automatically unlocked once you have 2 or more friends).',
    '**Discover Tab (`Scan`, `Connect IP`, `@Find` & Nearby DayPulse Users):** Contains your Nearby Discovery toggle, Connect Code, transport status chips, the **Scan** (Wi-Fi/Bluetooth), **Connect IP** (manual LAN), and **`@Find`** (PC Cloud remote directory) buttons, incoming/outgoing friend requests, and the **Nearby DayPulse Users** list.'
  ]);

  doc.h2('6.2 VIP Friends (`★`) & Reminders (`🔔`) Inside Individual Chats');
  doc.p(
    'To keep contact tiles clean and uncluttered, both the **Reminder Bell (`🔔`)** and the **VIP Partner Star (`★`)** live right inside each individual chat header (`ChatThreadScreen`), alongside Video Call, Voice Call, and `⋮` (Encryption & Safety Code, VIP Chat Wallpaper, Clear Chat). Once both users accept VIP status:'
  );
  doc.bullets([
    '**Instant Auto-Add Reminders & Tasks:** Tasks and reminders sent by a VIP friend bypass the manual "Accept" step and **automatically schedule onto your Calendar** with alarms enabled.',
    '**Per-Chat VIP Wallpaper Sync:** Unlocks optional mutual-consent wallpaper syncing exclusively for your VIP thread (see Section 9).'
  ]);

  doc.h2('6.3 Group Chats (Unlocks at 2+ Friends)');
  doc.numberedSteps([
    'Switch to the **Groups** internal tab inside Chat. Once you have **2 or more accepted friends**, tap **`+ New Group`**.',
    'Name the group, select 2 or more friends, and tap **Create**. DayPulse distributes group metadata and every message using **pairwise E2EE fan-out** (individually encrypted for each member\'s public key).',
    'Share text, photos, videos, documents, voice notes, tasks, and rich notes with the entire group, or launch the Collaborative Trip Planner Map (`🗺`). Offline members automatically receive queued messages when they come back online.'
  ]);

  // ==================== SECTION 7: CHAT THREADS, ATTACHMENTS & VOICE NOTES ====================
  doc.h1('7. Rich Chat Threads, Unified Attachments & Voice Notes', true);
  doc.p(
    'Every 1-on-1 and Group chat thread features a clean, decluttered composer with a single **`+` Attachment button**, press-and-hold **Voice Notes**, and fast built-in viewers.'
  );

  doc.figure(
    '07_chat_thread_and_media.png',
    'Figure 7 — 1-on-1 E2EE Chat Thread with VIP Auto-Added Reminder, Inline Media Preview, Voice Note Waveform, and Unified "+" Menu.'
  );

  doc.h2('7.1 Supported Attachment Formats & Speed');
  doc.table(
    ['Attachment Type', 'Supported Formats', 'Delivery & Built-In Experience'],
    [
      ['**Photos, Animated GIFs & Stickers**', 'JPG, PNG, WebP (animated), GIF, Keyboard IME & 24 Built-In Stickers', 'Native Android keyboard GIF & sticker insertion (Gboard, Samsung, SwiftKey via `Modifier.contentReceiver`), Web App clipboard paste, automatic Tenor/Giphy/GIF URL resolution into real animated E2EE GIFs, borderless transparent sticker display, and built-in **😊 Sticker Tray** + full-screen pinch-to-zoom viewer.'],
      ['**Videos**', 'MP4, WebM, MOV, MKV', 'Chunked encrypted streaming; plays directly in the built-in **in-app Video Player** with seek & pause controls.'],
      ['**Documents**', 'PDF, DOCX, XLSX, TXT, ZIP, etc.', 'Transfers encrypted up to 160 MB (PC Cloud) / LAN speed; opens cleanly via Android FileProvider.'],
      ['**Voice Notes**', 'AAC (`.m4a`) audio', 'Press & hold **🎤** to record, slide left to cancel, release to send; inline waveform playback with scrubbing.'],
      ['**Tasks, Notes & Reminders**', 'DayPulse native payloads', 'One-tap **Add to My Calendar** / **Save Note** — or **instant auto-add** for VIP friends!'],
      ['**Locations & Trip Maps**', 'GPS pins, Live GPS, Multi-stop Trip Plans', 'Inline OpenStreetMap preview card with **View Map**, external **Navigate**, real-time live pin updates, and **Open Collaborative Trip Map**.']
    ],
    [1850, 2250, 5260]
  );

  doc.h2('7.2 Rich Notification Popups & Clear Sent/Received Distinction');
  doc.bullets([
    '**Sender Avatar & Type Badge Popups (`DayPulseNotificationHelper`):** Incoming notifications display a circular sender initials avatar, the new Chat-Pulse status bar icon, a color-coded category subText pill (`💬 Text Message`, `📝 Received Note`, `✅ Received Task`, `⏰ Received Reminder`, `🖼️ Received Photo`, `🎬 Received Video`, `🎤 Received Voice Note`, `📎 Received File`), and concise details (note title/snippet, task schedule, duration, or file size).',
    '**Expandable Photo Previews:** Incoming images render an expandable `BigPictureStyle` thumbnail directly inside the Android notification shade.',
    '**Smart Tray Auto-Dismissal & Foreground Chat-Tile Popups (`v2.18`):** All chat and group system notifications carry dedicated tags (`dp_chat_peer:` / `dp_chat_group:`) so they automatically vanish from Android\'s notification tray the moment you view that conversation or bring DayPulse into the foreground (leaving task reminders, daily summary, and active calls untouched). While DayPulse is already open in the foreground, incoming messages never clutter the Android tray — instead, they pop directly onto the contact or group **chat tile** with an accent highlight, **`NEW`** pill, and live message preview (respecting Chat Lock privacy masking), plus a compact 4.5-second tappable top banner if you\'re on another tab or inside a different conversation.',
    '**`↗ Sent` vs. `↙ Received` Clarity:** Every shared task, rich note, reminder, photo, GIF, video, voice note, and file bubble in 1-on-1 and Group chats displays an explicit `↗ Sent` or `↙ Received` header tag.',
    '**Copy, Paste & Forward Messages (1-on-1 & Group, Android + Web PWA):** Tap or long-press any incoming or outgoing text message bubble to open **Message Options**: **Copy Text** (copies directly to system clipboard for pasting into any chat or app), **Forward to Contact or Group** (multi-select picker across all accepted friends and group chats with E2EE delivery), or **Edit Message** (for your own sent texts within 5 minutes, with countdown banner and E2EE `Edited` sync). Web PWA bubbles also allow direct native text selection.',
    '**Clear Chat & Safety Code:** Open `⋮` → **Clear Chat** to erase messages without unfriending, or **Verify Safety Code** to compare 12-digit E2EE fingerprints.'
  ]);

  doc.h2('7.3 Location Markers, Active Live Location & Group Trip Planner Map');
  doc.p(
    'DayPulse includes a **zero-API-key interactive OpenStreetMap engine** built directly in Jetpack Compose (`InteractiveOsmMapView`) with local RAM/disk tile caching and an offline coordinate-grid fallback — enabling private E2EE location sharing and collaborative trip planning without Google Maps tracking or billing keys.'
  );

  doc.figure(
    '12_location_and_trip_planner.png',
    'Figure 7B — Location Marker Cards, Active Live Location Sharing Banner, and the Collaborative Group Trip Planner Map.'
  );

  doc.bullets([
    '**Share Location Marker (1-on-1 & Group Chats):** Tap **`+` → Location**, pick **Drop Pin Marker**, and either **search any address/place name**, paste a **Google Maps share link**, tap **Use My GPS**, or tap anywhere on the map (which automatically reverse-geocodes the real street address). Recipients see an inline map preview card with one-tap **View Map** and **Navigate**.',
    '**Active Live Location (`15 min`, `30 min`, or `1 hr`):** Switch to the **Live Location** tab inside the Location dialog to broadcast battery-friendly native Android GPS updates (every 12s or 15m moved) encrypted end-to-end (`LIVE_LOCATION_UPDATE`). The shared map bubble updates **in place** for all recipients, while a persistent red **LIVE** banner at the top of the chat shows remaining duration and a 1-tap **Stop** button.',
    '**Collaborative Group Trip Planner Map (`🗺`) with Place Search:** Open from the **Map icon** in any Group Chat header, **`+` → Trip Map**, or any shared **Trip Map Plan** card. Type any business, landmark, or street address into the **Search bar** (powered by Android\'s Google Geocoder + Photon + OSM Nominatim), paste any **Google Maps link** (`maps.app.goo.gl` or `google.com/maps/place/...`), or tap **Maps ↗** to browse in Google Maps. Selecting a match flies the map to street level with a preview pin and **+ Add Stop** pre-filled with the place name, full street address, and suggested category (**Meetup**, **Stay**, **Food**, **Attraction**, **Parking**). Even manual map taps auto-resolve the street address via reverse geocoding.',
    '**Truly Collaborative Spot Quick-View & Editing (Notes, Schedules, Links & Media):** Any group member can tap **any numbered marker directly on the map** or **any stop card** to open the **Spot Quick-View & Editor** (`TripStopDetailDialog`), edit **Trip Info & Shared Overview Notes**, reorder stops (`↑ / ↓`), set **Day + Clock Time Schedules** (`Day 1–4` chips + native `TimePicker`), post multi-author **Spot Notes** with timestamps, attach clickable **Links** (restaurant menus, hotel bookings, tickets), and attach up to **4 Photos/Media** per spot (auto-compressed & materialized via `TripMediaStorage` with inline card thumbnails and full-screen pinch-to-zoom preview). Every edit syncs E2EE (`GROUP_TRIP_UPDATE`) to all group members and updates the shared **Trip Map Plan** card in chat.'
  ]);

  // ==================== SECTION 8: VOICE, VIDEO & SCREEN SHARING ====================
  doc.h1('8. Voice Calling, Video Calling & Live Screen Sharing', true);
  doc.p(
    'DayPulse includes real-time E2EE Voice Calls, Video Calls, and Live Screen Sharing across all **three transport tiers** — automatically routing over **Direct Wi-Fi LAN**, **4G/5G Mobile Data via Personal Cloud Server** (even with both Wi-Fi and Bluetooth turned off), or **Local Bluetooth**.'
  );

  doc.figure(
    '08_voice_video_screenshare.png',
    'Figure 8 — 3-Tier E2EE Calling (Wi-Fi LAN, 4G/5G PC Cloud WebSocket Relay, Bluetooth Fallback) and Hardware-Accelerated H.264 Screen Sharing.'
  );

  doc.h2('8.1 Automatic 3-Tier Calling Transport & Offline Shifting');
  doc.bullets([
    '**Tier 1 — Direct Wi-Fi LAN (Works With Zero Internet):** When both phones share a Wi-Fi network (even an offline local router with no 4G/5G or internet), DayPulse streams encrypted IMA-ADPCM audio (UDP) and hardware-accelerated H.264 video/screen share (TCP) directly phone-to-phone.',
    '**Tier 2 — 4G/5G Mobile Data via PC Personal Cloud (`PC Cloud Audio` / `PC Cloud Video`):** Whenever Wi-Fi is off, phones are on different networks, or Bluetooth is off, DayPulse routes ephemeral call signaling via SSE and streams E2EE audio, cellular-tuned H.264 camera video (`600 kbps`), and live screen share (`900 kbps`) through your PC server\'s zero-knowledge WebSocket relay (`/api/call-stream`) with instant keyframe sync when the video surface mounts.',
    '**Tier 3 — Instant Offline Shift (No 4G/5G Mobile Internet → Wi-Fi / Bluetooth Only):** If Android reports no active mobile internet and PC Cloud is disconnected, DayPulse **skips the cloud relay immediately (zero timeout delay)** and shifts directly to **Wi-Fi LAN** (Voice + Video) or **unpaired BLE L2CAP CoC / Classic RFCOMM Bluetooth** (Voice).',
    '**Bluetooth & Wired Headphones Support (`LocalVoiceCallEngine`):** DayPulse requests `USAGE_VOICE_COMMUNICATION` audio focus and routes voice automatically in priority order (**LE Audio Buds → Bluetooth HFP SCO → USB/Wired Headset → Earpiece**), supports hot-plugging headphones mid-call via `AudioDeviceCallback`, and displays the live route (`BT Audio`, `Headset`, or `Speaker`) on the call controls. *(Note: during offline Bluetooth-only phone-to-phone calls, sharing the phone\'s single Bluetooth radio with Bluetooth headphones can cause radio contention; Wi-Fi and 4G/5G PC Cloud calls have zero headphone interference.)*'
  ]);

  doc.h2('8.2 Screen Sharing Controls & Gestures');
  doc.table(
    ['Gesture / Control', 'Action During Live Screen Share'],
    [
      ['**Screen Share Button (🖥)**', 'Requests Android `MediaProjection` consent (Android 14/15 foreground service compliant) and streams your screen at 960px / 24 fps H.264.'],
      ['**Pinch-to-Zoom (`1×–4×`)**', 'Zoom in smoothly on spreadsheets, documents, or small UI text; drag to pan while zoomed in.'],
      ['**Double-Tap Viewport**', 'Instantly toggles between `1.0×` fit-to-screen and `2.2×` reading zoom.'],
      ['**Single-Tap Viewport / Full Button**', 'Toggles immersive fullscreen mode, hiding top and bottom bars for an unobstructed view.']
    ],
    [2800, 6560]
  );

  // ==================== SECTION 9: CHAT SETTINGS & WALLPAPERS ====================
  doc.h1('9. Chat Settings, Wallpapers & Mutual VIP Wallpaper Sync', true);
  doc.p(
    'Tap the **Settings** button in the Chat tab header to manage your entire messaging experience from one clean screen: Local Account editing, Nearby Mesh toggle, Personal Cloud Server connection, Chat Wallpapers, VIP Wallpaper Sync, and Sign Out.'
  );

  doc.figure(
    '09_chat_settings_cloud.png',
    'Figure 9 — Unified Chat Settings Screen: Local Account, PC Personal Cloud Setup, Default/Custom Wallpapers, VIP Sync, and Sign Out.'
  );

  doc.h2('9.1 Default & Custom Chat Wallpapers');
  doc.bullets([
    '**8 Built-In Presets:** Choose from **4 Light** and **4 Dark** crafted gradient/vector wallpapers tailored for bubble legibility.',
    '**Custom Device Photo:** Pick any photo from your phone gallery. DayPulse automatically corrects EXIF orientation, scales to crisp resolution (`<= 1920 px`), and adds a subtle contrast scrim so text always remains readable.'
  ]);

  doc.h2('9.2 How Mutual-Consent VIP Wallpaper Sync Works');
  doc.table(
    ['Your VIP Sync Toggle', 'VIP Friend\'s Toggle', 'Behavior When Either User Changes That VIP Chat\'s Wallpaper'],
    [
      ['**ON**', '**ON**', '**Syncs automatically (E2EE)** to both phones and applies **strictly to that VIP chat** (never changes your other chats).'],
      ['**ON**', '**OFF**', '**Does NOT sync.** Changes remain local on your device only.'],
      ['**OFF**', '**ON** or **OFF**', '**Does NOT sync.** Incoming remote wallpaper updates are ignored until both users enable ON.']
    ],
    [2000, 2000, 5360]
  );

  doc.h2('9.3 Last Seen, Read Receipts & Individual Chat Lock');
  doc.bullets([
    '**Reciprocal Last Seen / Last Active (`Chat Settings` / Web `Settings`):** Shows `Online` or `Last seen ...` on contact tiles and chat headers. Turning this toggle **OFF** hides your last-active time from everyone AND reciprocally hides everyone else\'s last-active time from you (enforced both on-device and on `DayPulseServer /api/presence`).',
    '**Color-Coded Sent / Delivered / Read Ticks & Reciprocal Read Receipts:** Outgoing messages display distinct color-coded status ticks — **Sent** (`✓` silver-white), **Delivered** (`✓✓` warm amber), and **Read** (`✓✓` bright cyan). Turning **Message Read Receipts OFF** stops sending read receipts and restricts your own bubbles strictly to **Sent** and **Delivered** (never showing Read status).',
    '**Per-Contact Lock in Chat Settings (OFF by Default):** Toggle lock ON/OFF for any individual accepted contact in **Chat Settings** (Android) or **Settings → Individual Chat Lock** (Web App PWA).',
    '**Biometrics + Backup PIN (Android) / PIN-Only (Web PWA):** Uses Android `BiometricPrompt` (Fingerprint / Face) with a salted **PBKDF2-SHA256** 4–6 digit backup PIN on Android, and PBKDF2-SHA256 PIN-only on the Web App PWA. Turning off a lock requires verifying your current PIN or Biometrics first.',
    '**Notification & Tile Privacy Masking:** Locked contacts display `Locked chat` instead of message snippets, and Android notifications automatically mask message text & photo thumbnails as `🔒 Locked Message • New encrypted message — Unlock to view`.'
  ]);

  // ==================== SECTION 10: APP SETTINGS & CUSTOM THEMES ====================
  doc.h1('10. App Settings: Display Photo, Daily Summary & Custom Themes', true);
  doc.p(
    '**Tab 4: Settings** lets you personalize DayPulse\'s look, profile identity, and morning routine notifications — with every visual change persisting across restarts and syncing to your Home Screen Widgets.'
  );

  doc.figure(
    '10_app_settings_themes.png',
    'Figure 10 — Tab 4 (App Settings): Profile Display Photo, Daily Summary Notification, Appearance Mode, and 3-Color Custom Theme Builder.'
  );

  doc.h2('10.1 Key Personalization Features');
  doc.bullets([
    '**Profile & Display Photo (Pins 1 & 5):** Enter your name, birthday (automatically calculates your exact age), and daily focus goal. Upload or capture a display photo that appears on both Settings and the Calendar landing tab.',
    '**Separate Notification & Call Sounds (`NotificationSoundManager`):** Out of the box, **Chats** play a crisp 2-note *DayPulse Chat Pop* while **Activities** (Task Reminders, Daily Summary, Shared Tasks, Shared Notes, Friend Reminders) play a warm 3-note *DayPulse Calm Bell*. Toggle **Use Android Notification Sound / Ringtone** and open the native Android sound picker to choose any system sound or ringtone for **Chats**, **Calls**, or **Activities**, complete with one-tap **▶ Preview** buttons and instant Android 8+ dynamic channel updates.',
    '**Daily Summary Notification (Pin 2):** Toggle ON and choose your preferred morning time (e.g., `7:30 AM`) to receive a concise briefing of all Simple and Complex tasks scheduled for the day. Tapping the notification opens **Tab 2 (Today)** directly.',
    '**System / Day / Night Mode (Pin 3):** Choose **System** (follows Android), **Day**, or **Night**. Updates the app UI, system status/nav bar contrast, and all 3 Home Screen Widgets instantly.',
    '**Custom 3-Color Theme Builder (Pin 4):** Create up to **4 User-Created Themes** by choosing **Primary**, **Secondary**, and **Tertiary** colors in the interactive HSV + swatch color picker. Apply any theme, mark it as your **Default**, or delete it safely anytime.',
    '**Main App Lock & Privacy (Pin 5 — OFF by Default):** Toggle **App Lock** in Main Settings to protect the entire DayPulse app with **Biometrics (Fingerprint / Face) + 4–6 digit backup PIN** on Android (or **PIN-only** on the Web App PWA). Configure auto-lock timing (`Immediate`, `1 min`, or `5 min` after leaving the app) and change your PIN anytime after verifying your current PIN. Incoming voice/video calls still ring normally.'
  ]);

  // ==================== SECTION 11: PERSONAL CLOUD SERVER & TAILSCALE ====================
  doc.h1('11. Self-Hosted PC Personal Cloud Server & Remote Access', true);
  doc.p(
    'To chat across different Wi-Fi networks, over **4G/5G mobile data**, or send encrypted messages/media while a friend\'s phone is offline, DayPulse pairs with your lightweight, zero-dependency **Node.js Personal Cloud Relay Server** (`DayPulseServer/`).'
  );

  doc.figure(
    '11_personal_cloud_tailscale.png',
    'Figure 11 — Live PC Personal Cloud Dashboard, Tailscale Private 4G/5G Mesh, Silent Windows Auto-Start, and Future Custom Domain Support.'
  );

  doc.h2('11.1 How Your Personal Cloud Works');
  doc.bullets([
    '**Zero-Knowledge Storage:** Your PC holds only E2EE ciphertext envelopes in `data/queue.json` (up to 14 days) and temporary encrypted media blobs in `data/media/`, deleting each item the moment all recipients confirm delivery.',
    '**Real-Time SSE Push & Call Relay:** Connected phones maintain a battery-friendly Server-Sent Events stream (`GET /api/events`) for instant message/call signaling, plus a zero-knowledge binary WebSocket relay (`GET /api/call-stream`) for live E2EE voice, video, and screen-sharing calls over 4G/5G.',
    '**Silent Windows Auto-Start:** `install-autostart.bat` installs a Windows Startup shortcut launching `start-server-silent.vbs` completely hidden at login (manageable via `stop-server.bat`, `uninstall-autostart.bat`, or Task Manager → Startup apps).',
    '**Live PC Dashboard:** Open `http://localhost:8787/` on your PC anytime to see online phones, registered users, queued items, your active Tailscale URL (`http://100.x.y.z:8787`), and your auto-generated passcode (`DayPulseServer/data/passcode.txt`).'
  ]);

  doc.h2('11.2 Remote Access & Mobile Web App (PWA) for Non-Android Users');
  doc.p(
    'With **Tailscale Funnel HTTPS** (`tailscale funnel --bg http://127.0.0.1:8787`), your PC serves a valid Let\'s Encrypt HTTPS URL (`https://your-pc.tailnet.ts.net`) that delivers the full **DayPulse Mobile Web App (PWA)** directly to **iPhone (Safari), iPad, and desktop browsers** — with zero VPN app required on friends\' devices.'
  );
  doc.bullets([
    '**Install on iPhone / Mobile:** Non-Android friends open `https://your-pc.tailnet.ts.net` in Safari/Chrome → tap **Share → Add to Home Screen** → open the Chat tab and enter a Display Name, `@handle`, and your Server Passcode.',
    '**100% E2EE Interop With Android:** Browser Web Crypto (`public/crypto.js`) implements the exact same `ECDH P-256 + HKDF-SHA256 + AES-256-GCM` and `"DPE1"` chunked media stream format as Android, so iPhone Web users and Android users chat, edit messages, share tasks/notes/reminders/photos/locations, and co-edit **Collaborative Group Trip Planner Maps** live together.',
    '**Automatic Admin Security Lockdown:** Visiting `http://localhost:8787/` on your PC opens the full **Admin & Performance Console** (strictly localhost-only — `/admin` and `/api/admin/*` return `401 Unauthorized` remotely even if someone knows the chat passcode), whereas external Tailscale Funnel visitors see only the passcode-gated DayPulse Web App.',
    '**User Kick, Ban/Unban & Live Performance Metrics (`v1.3.0`):** From `http://localhost:8787/`, you can instantly **Kick** a connected user (drops SSE & active call sockets immediately), **Ban / Unban** (`data/banned.json`, blocks reconnects with `403` and hides them from `@Find`), **Rotate Server Passcode** in one click, clear per-user queues or orphan media, and monitor live **RAM, CPU %, Event Loop lag, Avg/p95 API latency, 5-minute throughput sparkline, call/media bandwidth, `401`/`403` intrusion counts, and the live Audit Log**.'
  ]);
  doc.table(
    ['Feature', 'Tailscale Funnel HTTPS (Active Primary)', 'Cloudflare Tunnel (Optional Custom Domain)'],
    [
      ['**Phone / Browser Setup**', 'Zero extra apps on friends\' phones — open `https://your-pc.tailnet.ts.net` in Safari/Chrome (PWA) or paste into Android DayPulse.', 'Same zero-VPN UX using your own vanity URL (`https://daypulse.yourdomain.com`).'],
      ['**Privacy & Cost**', '**\$0** permanent Let\'s Encrypt HTTPS, passcode-gated APIs, localhost-only Admin Dashboard, full E2EE.', 'Free tunnel (requires ~\$10/yr custom domain for permanent URL).'],
      ['**How to Launch**', 'Runs automatically via `tailscale funnel --bg http://127.0.0.1:8787` + `start-server-silent.vbs`.', 'Save Cloudflare tunnel token into `data/cloudflare-token.txt` and run `start-cloudflare-tunnel.bat`.']
    ],
    [1700, 3830, 3830]
  );

  doc.h2('11.3 Docker, AWS Deployment Kit & Automatic Primary ↔ Backup Failover');
  doc.p(
    'To keep DayPulse available even while your primary Windows PC is rebooting or undergoing maintenance, `DayPulseServer/` includes a complete **Docker & AWS deployment kit** and the Android app supports **automatic Primary ↔ Backup failover**.'
  );
  doc.bullets([
    '**Production Container Stack (`DayPulseServer/`):** `Dockerfile` (`node:20-alpine`, non-root user, `/app/data` persistence, built-in `HEALTHCHECK` against unauthenticated `GET /api/ping`), `docker-compose.yml` with an optional `--profile https` **Caddy 2** reverse proxy (`Caddyfile` configured with automatic Let\'s Encrypt TLS and `flush_interval -1` for SSE & WebSocket call streaming), and `.env.example` for `DAYPULSE_PASSCODE` and `DAYPULSE_DOMAIN`.',
    '**Deployment Options (`DEPLOY_DOCKER_AWS.md`):** Deploy in minutes on an **AWS Lightsail VPS** (~USD 5/mo, recommended for persistent `/app/data` volumes + zero-config Caddy HTTPS), **AWS Lightsail Container Service** (~USD 7/mo), or a **2nd PC** running Docker or Node.js + Tailscale Funnel.',
    '**Android Automatic Primary ↔ Backup Failover:** In **Chat Settings → Personal Cloud Server**, enter an optional **Backup / Failover URL** (AWS container or 2nd PC) sharing the same `DAYPULSE_PASSCODE`, and verify each endpoint independently with **Test Primary** and **Test Backup**.',
    '**Zero-Touch Failover & 60s Primary Recovery:** If your Primary server goes offline, `CloudRelayTransport` immediately registers and opens SSE against the Backup URL, displaying **`Cloud (Backup)`** in the Chat header (`Connected (Backup Failover) • Checking Primary...` in Chat Settings). While on Backup, a lightweight background probe checks `<primary>/api/health` every 60 seconds and seamlessly fails back to Primary the moment it recovers.'
  ]);

  // ==================== SECTION 12: SECURITY, PRIVACY & PERMISSIONS ====================
  doc.h1('12. Security, Privacy & Android Permissions Reference', true);
  doc.p(
    'DayPulse is engineered for **offline autonomy and strict privacy**. Core task tracking, calendar, notes, themes, and widgets require **zero internet access** and **no special usage access**.'
  );

  doc.table(
    ['Permission / Capability', 'Required For', 'When Requested'],
    [
      ['**Internet / Wi-Fi State**', 'Optional local Wi-Fi LAN mesh, Wi-Fi calls, and your own PC Personal Cloud Server', 'Standard install permission; core tasks & notes work 100% offline in Airplane Mode.'],
      ['**Notifications (`POST_NOTIFICATIONS`)**', 'Task reminders, Daily Summary notifications, incoming chat & call alerts', 'Requested gracefully only when you enable reminders or chat notifications.'],
      ['**Bluetooth (`BLUETOOTH_SCAN / CONNECT / ADVERTISE`)**', 'Nearby Bluetooth friend discovery, offline Bluetooth chat, and BT voice calling', 'Requested only when you enable Nearby Mesh or Bluetooth discovery.'],
      ['**Camera & Microphone**', 'Display photo capture, Voice Notes, Voice Calls, and Video Calls', 'Requested on-demand only when you tap Camera, Mic, or start/answer a call.'],
      ['**Location (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`)**', 'Snapping to GPS for Location Markers, Active Live Location sharing, and live member pins on Group Trip Maps', 'Requested strictly on-demand when you tap **Use My GPS** or start **Live Location**; manual map pinning works with zero location permission.'],
      ['**Screen Capture (`MediaProjection`)**', 'Live Screen Sharing during a Wi-Fi video call', 'Explicit Android system consent dialog every single time you start Screen Share.']
    ],
    [2500, 3430, 3430]
  );

  doc.callout(
    'Battery-Smart Adaptive Nearby Discovery (~85–90% Lower Idle Drain)',
    'DayPulse separates passive listening (TCP server, BLE GATT/RFCOMM servers, PC Cloud SSE — ~0% idle battery) from active peer discovery. NSD browsing + Wi-Fi MulticastLock auto-release after 20-second bursts; BLE scanning stops after 12–15s bursts while BLE advertising runs at low-power 1 Hz; and background LAN UDP beacons pause automatically whenever Personal Cloud Server is connected (or slow to 45s when offline).',
    '0CA678',
    'ECFDF5'
  );

  doc.callout(
    'How to Update This Document When Adding New Features',
    '1. Add or update screen plates in `DayPulse/docs/render_manual_images.js`.\n2. Update sections, tables, and revision history in `DayPulse/docs/build_product_manual.js`.\n3. Run `node docs/render_manual_images.js` followed by `node docs/build_product_manual.js` to regenerate `docs/DayPulse_Product_Design_and_User_Manual.docx`.',
    '7950F2',
    'F5F3FF'
  );

  const zipBuf = doc.buildBuffer();
  fs.writeFileSync(OUTPUT_DOCX, zipBuf);
  const sizeMb = (zipBuf.length / (1024 * 1024)).toFixed(2);
  console.log(`[OK] Generated ${OUTPUT_DOCX} (${sizeMb} MB, ${doc.images.length} embedded PNG figures)`);
}

generateManual();
