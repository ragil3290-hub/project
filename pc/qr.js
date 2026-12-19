/* Pure-JS Offline QR Code Generator (ISO/IEC 18004, Byte Mode, ECC Level L, Versions 1-6) */
(function (global) {
  'use strict';

  const EXP = new Uint8Array(512);
  const LOG = new Uint8Array(256);
  (function initGF() {
    let x = 1;
    for (let i = 0; i < 255; i++) {
      EXP[i] = x;
      LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11d;
    }
    for (let i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
  })();

  function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return EXP[LOG[a] + LOG[b]];
  }

  function rsGeneratorPoly(ecLen) {
    let poly = [1];
    for (let i = 0; i < ecLen; i++) {
      const next = new Array(poly.length + 1).fill(0);
      const factor = EXP[i];
      for (let j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], factor);
      }
      poly = next;
    }
    return poly;
  }

  function rsEncode(data, ecLen) {
    const gen = rsGeneratorPoly(ecLen);
    const res = new Uint8Array(data.length + ecLen);
    res.set(data);
    for (let i = 0; i < data.length; i++) {
      const coef = res[i];
      if (coef !== 0) {
        for (let j = 0; j < gen.length; j++) {
          res[i + j] ^= gfMul(gen[j], coef);
        }
      }
    }
    return res.slice(data.length);
  }

  // ECC Level L parameters for Versions 1..6
  const VERSIONS = [
    null,
    { version: 1, size: 21, totalData: 19, ecPerBlock: 7, blocks: [19], align: [] },
    { version: 2, size: 25, totalData: 34, ecPerBlock: 10, blocks: [34], align: [6, 18] },
    { version: 3, size: 29, totalData: 55, ecPerBlock: 15, blocks: [55], align: [6, 22] },
    { version: 4, size: 33, totalData: 80, ecPerBlock: 20, blocks: [80], align: [6, 26] },
    { version: 5, size: 37, totalData: 108, ecPerBlock: 26, blocks: [108], align: [6, 30] },
    { version: 6, size: 41, totalData: 136, ecPerBlock: 18, blocks: [68, 68], align: [6, 34] }
  ];

  function toUtf8Bytes(str) {
    if (typeof TextEncoder !== 'undefined') {
      return Array.from(new TextEncoder().encode(str));
    }
    const bytes = [];
    for (let i = 0; i < str.length; i++) {
      const c = str.charCodeAt(i);
      if (c < 0x80) bytes.push(c);
      else if (c < 0x800) bytes.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
      else bytes.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
    }
    return bytes;
  }

  function pickVersion(byteLen) {
    for (let v = 1; v < VERSIONS.length; v++) {
      const spec = VERSIONS[v];
      // Byte mode: 4 bits mode + 8 bits length (for versions 1-9) + 8*byteLen
      if (byteLen <= spec.totalData - 2) return spec;
    }
    return null;
  }

  function buildCodewords(bytes, spec) {
    const bits = [];
    function pushBits(val, len) {
      for (let i = len - 1; i >= 0; i--) bits.push((val >> i) & 1);
    }

    pushBits(0b0100, 4); // Byte mode
    pushBits(bytes.length, 8);
    for (const b of bytes) pushBits(b, 8);

    const maxBits = spec.totalData * 8;
    const termLen = Math.min(4, maxBits - bits.length);
    pushBits(0, termLen);
    while (bits.length % 8 !== 0) bits.push(0);

    const data = [];
    for (let i = 0; i < bits.length; i += 8) {
      let byte = 0;
      for (let j = 0; j < 8; j++) byte = (byte << 1) | bits[i + j];
      data.push(byte);
    }

    let padIdx = 0;
    const padBytes = [0xec, 0x11];
    while (data.length < spec.totalData) {
      data.push(padBytes[padIdx % 2]);
      padIdx++;
    }

    // Split into blocks & compute EC
    const dataBlocks = [];
    const ecBlocks = [];
    let offset = 0;
    for (const len of spec.blocks) {
      const slice = Uint8Array.from(data.slice(offset, offset + len));
      dataBlocks.push(slice);
      ecBlocks.push(rsEncode(slice, spec.ecPerBlock));
      offset += len;
    }

    // Interleave data codewords then EC codewords
    const finalBytes = [];
    const maxDataLen = Math.max(...spec.blocks);
    for (let i = 0; i < maxDataLen; i++) {
      for (const blk of dataBlocks) {
        if (i < blk.length) finalBytes.push(blk[i]);
      }
    }
    for (let i = 0; i < spec.ecPerBlock; i++) {
      for (const blk of ecBlocks) {
        if (i < blk.length) finalBytes.push(blk[i]);
      }
    }
    return finalBytes;
  }

  function createMatrix(size) {
    const grid = Array.from({ length: size }, () => new Int8Array(size));
    const reserved = Array.from({ length: size }, () => new Uint8Array(size));
    return { grid, reserved, size };
  }

  function setModule(m, r, c, val, isFunc) {
    m.grid[r][c] = val ? 1 : 0;
    if (isFunc) m.reserved[r][c] = 1;
  }

  function drawFinder(m, row, col) {
    for (let dr = -1; dr <= 7; dr++) {
      for (let dc = -1; dc <= 7; dc++) {
        const r = row + dr;
        const c = col + dc;
        if (r < 0 || r >= m.size || c < 0 || c >= m.size) continue;
        const inOuter = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
        const onBorder = dr === 0 || dr === 6 || dc === 0 || dc === 6;
        const inCenter = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
        setModule(m, r, c, inOuter && (onBorder || inCenter), true);
      }
    }
  }

  function drawAlignment(m, row, col) {
    for (let dr = -2; dr <= 2; dr++) {
      for (let dc = -2; dc <= 2; dc++) {
        const r = row + dr;
        const c = col + dc;
        const dark = Math.max(Math.abs(dr), Math.abs(dc)) !== 1;
        setModule(m, r, c, dark, true);
      }
    }
  }

  function reserveFormatInfo(m) {
    const n = m.size;
    for (let i = 0; i <= 8; i++) {
      if (i !== 6) {
        m.reserved[8][i] = 1;
        m.reserved[i][8] = 1;
      }
    }
    for (let i = 0; i < 8; i++) m.reserved[8][n - 1 - i] = 1;
    for (let i = 0; i < 7; i++) m.reserved[n - 1 - i][8] = 1;
    setModule(m, n - 8, 8, 1, true); // Dark module
  }

  function computeFormatBits(maskId) {
    // ECC Level L indicator = 01
    const data = (0b01 << 3) | maskId;
    let rem = data << 10;
    const poly = 0b10100110111;
    for (let i = 14; i >= 10; i--) {
      if ((rem >> i) & 1) rem ^= poly << (i - 10);
    }
    return ((data << 10) | rem) ^ 0b101010000010010;
  }

  function applyFormatBits(m, maskId) {
    const bits = computeFormatBits(maskId);
    const n = m.size;
    const getBit = (idx) => (bits >> idx) & 1;

    // Around top-left finder
    for (let i = 0; i <= 5; i++) setModule(m, 8, i, getBit(14 - i), true);
    setModule(m, 8, 7, getBit(8), true);
    setModule(m, 8, 8, getBit(7), true);
    setModule(m, 7, 8, getBit(6), true);
    for (let i = 0; i <= 5; i++) setModule(m, 5 - i, 8, getBit(5 - i), true);

    // Bottom-left and top-right
    for (let i = 0; i <= 6; i++) setModule(m, n - 1 - i, 8, getBit(14 - i), true);
    for (let i = 0; i <= 7; i++) setModule(m, 8, n - 8 + i, getBit(7 - i), true);
  }

  function maskFn(maskId, r, c) {
    switch (maskId) {
      case 0: return (r + c) % 2 === 0;
      case 1: return r % 2 === 0;
      case 2: return c % 3 === 0;
      case 3: return (r + c) % 3 === 0;
      case 4: return (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
      case 5: return ((r * c) % 2) + ((r * c) % 3) === 0;
      case 6: return (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
      case 7: return (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
      default: return false;
    }
  }

  function placeDataBits(m, codewords, maskId) {
    const bits = [];
    for (const cw of codewords) {
      for (let i = 7; i >= 0; i--) bits.push((cw >> i) & 1);
    }
    let idx = 0;
    const n = m.size;
    let upward = true;
    for (let col = n - 1; col >= 1; col -= 2) {
      if (col === 6) col--;
      for (let step = 0; step < n; step++) {
        const r = upward ? n - 1 - step : step;
        for (let dc = 0; dc < 2; dc++) {
          const c = col - dc;
          if (!m.reserved[r][c]) {
            let bit = idx < bits.length ? bits[idx++] : 0;
            if (maskFn(maskId, r, c)) bit ^= 1;
            m.grid[r][c] = bit;
          }
        }
      }
      upward = !upward;
    }
  }

  function penaltyScore(m) {
    const n = m.size;
    let score = 0;
    // Run-length checks
    for (let r = 0; r < n; r++) {
      let run = 1;
      for (let c = 1; c < n; c++) {
        if (m.grid[r][c] === m.grid[r][c - 1]) {
          run++;
        } else {
          if (run >= 5) score += 3 + (run - 5);
          run = 1;
        }
      }
      if (run >= 5) score += 3 + (run - 5);
    }
    for (let c = 0; c < n; c++) {
      let run = 1;
      for (let r = 1; r < n; r++) {
        if (m.grid[r][c] === m.grid[r - 1][c]) {
          run++;
        } else {
          if (run >= 5) score += 3 + (run - 5);
          run = 1;
        }
      }
      if (run >= 5) score += 3 + (run - 5);
    }
    // 2x2 blocks
    for (let r = 0; r < n - 1; r++) {
      for (let c = 0; c < n - 1; c++) {
        const v = m.grid[r][c];
        if (v === m.grid[r][c + 1] && v === m.grid[r + 1][c] && v === m.grid[r + 1][c + 1]) {
          score += 3;
        }
      }
    }
    // Dark balance
    let dark = 0;
    for (let r = 0; r < n; r++) {
      for (let c = 0; c < n; c++) dark += m.grid[r][c];
    }
    const pct = (dark * 100) / (n * n);
    score += Math.floor(Math.abs(pct - 50) / 5) * 10;
    return score;
  }

  function encodeMatrix(text) {
    let bytes = toUtf8Bytes(String(text || ''));
    let spec = pickVersion(bytes.length);
    if (!spec) {
      bytes = bytes.slice(0, 134);
      spec = VERSIONS[6];
    }
    const codewords = buildCodewords(bytes, spec);
    let bestMatrix = null;
    let bestScore = Infinity;

    for (let maskId = 0; maskId < 8; maskId++) {
      const m = createMatrix(spec.size);
      drawFinder(m, 0, 0);
      drawFinder(m, 0, spec.size - 7);
      drawFinder(m, spec.size - 7, 0);

      // Timing patterns
      for (let i = 8; i < spec.size - 8; i++) {
        setModule(m, 6, i, i % 2 === 0, true);
        setModule(m, i, 6, i % 2 === 0, true);
      }

      // Alignment patterns (skipping finder corners)
      for (const r of spec.align) {
        for (const c of spec.align) {
          if (m.reserved[r][c]) continue;
          drawAlignment(m, r, c);
        }
      }

      reserveFormatInfo(m);
      placeDataBits(m, codewords, maskId);
      applyFormatBits(m, maskId);

      const s = penaltyScore(m);
      if (s < bestScore) {
        bestScore = s;
        bestMatrix = m.grid;
      }
    }
    return bestMatrix;
  }

  function drawToCanvas(canvas, text, sizePx, marginModules) {
    const matrix = encodeMatrix(text);
    const n = matrix.length;
    const quiet = typeof marginModules === 'number' ? marginModules : 3;
    const total = n + quiet * 2;
    const scale = Math.max(1, Math.floor((sizePx || 180) / total));
    const dim = total * scale;
    canvas.width = dim;
    canvas.height = dim;
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect(0, 0, dim, dim);
    ctx.fillStyle = '#0F172A';
    for (let r = 0; r < n; r++) {
      for (let c = 0; c < n; c++) {
        if (matrix[r][c]) {
          ctx.fillRect((c + quiet) * scale, (r + quiet) * scale, scale, scale);
        }
      }
    }
  }

  function toDataUrl(text, sizePx) {
    if (typeof document === 'undefined') return '';
    const canvas = document.createElement('canvas');
    drawToCanvas(canvas, text, sizePx || 240, 3);
    return canvas.toDataURL('image/png');
  }

  function toSvg(text, sizePx) {
    const matrix = encodeMatrix(text);
    const n = matrix.length;
    const quiet = 2;
    const total = n + quiet * 2;
    const rects = [];
    for (let r = 0; r < n; r++) {
      for (let c = 0; c < n; c++) {
        if (matrix[r][c]) rects.push(`<rect x="${c + quiet}" y="${r + quiet}" width="1" height="1"/>`);
      }
    }
    const sz = sizePx || 110;
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${total} ${total}" width="${sz}" height="${sz}" shape-rendering="crispEdges"><rect width="${total}" height="${total}" fill="#FFFFFF"/><g fill="#0F172A">${rects.join('')}</g></svg>`;
  }

  global.NotaQR = {
    encodeMatrix,
    drawToCanvas,
    toDataUrl,
    toSvg
  };
})(typeof window !== 'undefined' ? window : globalThis);
