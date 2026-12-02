(function (global) {
  "use strict";

  function clamp(v, min, max) {
    return v < min ? min : (v > max ? max : v);
  }

  function solveCubicBezier(x, x1, y1, x2, y2) {
    if (x <= 0) return 0;
    if (x >= 1) return 1;
    if (Math.abs(x1 - y1) < 1e-4 && Math.abs(x2 - y2) < 1e-4) return x;

    var cx = 3 * x1;
    var bx = 3 * (x2 - x1) - cx;
    var ax = 1 - cx - bx;

    var cy = 3 * y1;
    var by = 3 * (y2 - y1) - cy;
    var ay = 1 - cy - by;

    function sampleX(u) { return ((ax * u + bx) * u + cx) * u; }
    function sampleY(u) { return ((ay * u + by) * u + cy) * u; }
    function sampleDX(u) { return (3 * ax * u + 2 * bx) * u + cx; }

    var u = x;
    for (var i = 0; i < 8; i++) {
      var err = sampleX(u) - x;
      if (Math.abs(err) < 1e-6) return sampleY(u);
      var dx = sampleDX(u);
      if (Math.abs(dx) < 1e-6) break;
      u -= err / dx;
    }

    var lo = 0, hi = 1;
    u = x;
    for (var j = 0; j < 18; j++) {
      var val = sampleX(u);
      if (Math.abs(val - x) < 1e-6) break;
      if (x > val) lo = u; else hi = u;
      u = 0.5 * (lo + hi);
    }
    return sampleY(u);
  }

  function pickTangent(obj, idx, fallback) {
    if (!obj) return fallback;
    if (Array.isArray(obj)) return obj[Math.min(idx, obj.length - 1)] ?? fallback;
    return typeof obj === "number" ? obj : fallback;
  }

  function hasNonZero(arr) {
    if (!arr) return false;
    for (var i = 0; i < arr.length; i++) {
      if (Math.abs(arr[i]) > 1e-5) return true;
    }
    return false;
  }

  function evalProp(prop, frame, defVal) {
    if (prop === undefined || prop === null) return defVal;
    if (typeof prop === "number" || Array.isArray(prop)) return prop;
    var k = prop.k;
    if (k === undefined || k === null) return defVal;

    if (prop.a === 0 || !Array.isArray(k) || k.length === 0 || typeof k[0] === "number" || k[0].v !== undefined) {
      return k;
    }

    var len = k.length;
    if (frame <= (k[0].t ?? 0)) {
      return k[0].s !== undefined ? k[0].s : defVal;
    }
    var last = k[len - 1];
    if (frame >= (last.t ?? 0)) {
      if (last.s !== undefined) return last.s;
      if (len >= 2 && k[len - 2].e !== undefined) return k[len - 2].e;
      return defVal;
    }

    var idx = 0;
    for (var i = 0; i < len - 1; i++) {
      if (frame >= (k[i].t ?? 0) && frame < (k[i + 1].t ?? 0)) {
        idx = i;
        break;
      }
    }

    var kf = k[idx];
    var nextKf = k[idx + 1];
    var sVal = kf.s;
    var eVal = kf.e !== undefined ? kf.e : nextKf.s;
    if (sVal === undefined) return defVal;
    if (kf.h === 1 || eVal === undefined) return sVal;

    var dt = (nextKf.t ?? 0) - (kf.t ?? 0);
    var u = dt > 1e-6 ? clamp((frame - (kf.t ?? 0)) / dt, 0, 1) : 1;

    // Shape path keyframe array [{ v, i, o, c }]
    if (Array.isArray(sVal) && sVal.length > 0 && typeof sVal[0] === "object" && sVal[0].v) {
      var ox = pickTangent(kf.o && kf.o.x, 0, 0);
      var oy = pickTangent(kf.o && kf.o.y, 0, 0);
      var ix = pickTangent(kf.i && kf.i.x, 0, 1);
      var iy = pickTangent(kf.i && kf.i.y, 0, 1);
      var eu = (kf.i && kf.o) ? solveCubicBezier(u, ox, oy, ix, iy) : u;
      return [interpolateShapePath(sVal[0], (Array.isArray(eVal) ? eVal[0] : eVal), eu)];
    }

    if (Array.isArray(sVal)) {
      // Spatial tangent support (to / ti)
      if ((kf.to || kf.ti) && (hasNonZero(kf.to) || hasNonZero(kf.ti))) {
        var ox0 = pickTangent(kf.o && kf.o.x, 0, 0);
        var oy0 = pickTangent(kf.o && kf.o.y, 0, 0);
        var ix0 = pickTangent(kf.i && kf.i.x, 0, 1);
        var iy0 = pickTangent(kf.i && kf.i.y, 0, 1);
        var su = (kf.i && kf.o) ? solveCubicBezier(u, ox0, oy0, ix0, iy0) : u;
        var inv = 1 - su;
        var outArr = new Array(sVal.length);
        for (var d = 0; d < sVal.length; d++) {
          var p0 = sVal[d];
          var p3 = eVal[d] !== undefined ? eVal[d] : p0;
          var p1 = p0 + (kf.to ? (kf.to[d] || 0) : 0);
          var p2 = p3 + (kf.ti ? (kf.ti[d] || 0) : 0);
          outArr[d] = inv * inv * inv * p0 + 3 * inv * inv * su * p1 + 3 * inv * su * su * p2 + su * su * su * p3;
        }
        return outArr;
      }

      var res = new Array(sVal.length);
      for (var c = 0; c < sVal.length; c++) {
        var oxC = pickTangent(kf.o && kf.o.x, c, 0);
        var oyC = pickTangent(kf.o && kf.o.y, c, 0);
        var ixC = pickTangent(kf.i && kf.i.x, c, 1);
        var iyC = pickTangent(kf.i && kf.i.y, c, 1);
        var euC = (kf.i && kf.o) ? solveCubicBezier(u, oxC, oyC, ixC, iyC) : u;
        var ev = eVal[c] !== undefined ? eVal[c] : sVal[c];
        res[c] = sVal[c] + (ev - sVal[c]) * euC;
      }
      return res;
    }

    var oxS = pickTangent(kf.o && kf.o.x, 0, 0);
    var oyS = pickTangent(kf.o && kf.o.y, 0, 0);
    var ixS = pickTangent(kf.i && kf.i.x, 0, 1);
    var iyS = pickTangent(kf.i && kf.i.y, 0, 1);
    var euS = (kf.i && kf.o) ? solveCubicBezier(u, oxS, oyS, ixS, iyS) : u;
    return sVal + (eVal - sVal) * euS;
  }

  function evalPosition(pProp, frame) {
    if (!pProp) return [0, 0, 0];
    if (pProp.s === true) {
      return [
        Number(evalProp(pProp.x, frame, 0)),
        Number(evalProp(pProp.y, frame, 0)),
        0
      ];
    }
    return evalProp(pProp, frame, [0, 0, 0]);
  }

  function interpolateShapePath(s, e, t) {
    if (!s || !e || !s.v || !e.v) return s || e;
    var n = Math.min(s.v.length, e.v.length);
    var v = new Array(n), iArr = new Array(n), oArr = new Array(n);
    for (var k = 0; k < n; k++) {
      v[k] = [
        s.v[k][0] + (e.v[k][0] - s.v[k][0]) * t,
        s.v[k][1] + (e.v[k][1] - s.v[k][1]) * t
      ];
      iArr[k] = [
        s.i[k][0] + (e.i[k][0] - s.i[k][0]) * t,
        s.i[k][1] + (e.i[k][1] - s.i[k][1]) * t
      ];
      oArr[k] = [
        s.o[k][0] + (e.o[k][0] - s.o[k][0]) * t,
        s.o[k][1] + (e.o[k][1] - s.o[k][1]) * t
      ];
    }
    return { v: v, i: iArr, o: oArr, c: !!s.c };
  }

  function lottieColorToCss(col, extraOpacity) {
    if (!col || col.length < 3) return "rgba(0,0,0,1)";
    var maxRgb = Math.max(col[0], col[1], col[2]);
    var scale = maxRgb > 1.001 ? 1 : 255;
    var r = clamp(Math.round(col[0] * scale), 0, 255);
    var g = clamp(Math.round(col[1] * scale), 0, 255);
    var b = clamp(Math.round(col[2] * scale), 0, 255);
    var a = col.length >= 4 ? (col[3] > 1.001 ? col[3] / 255 : col[3]) : 1;
    a = clamp(a * (extraOpacity !== undefined ? extraOpacity : 1), 0, 1);
    return "rgba(" + r + "," + g + "," + b + "," + a.toFixed(4) + ")";
  }

  function applyTransform(ctx, tr, frame) {
    if (!tr) return 1;
    var p = evalPosition(tr.p, frame);
    var a = evalProp(tr.a, frame, [0, 0, 0]);
    var s = evalProp(tr.s, frame, [100, 100, 100]);
    var r = evalProp(tr.r !== undefined ? tr.r : tr.rz, frame, 0);
    var o = evalProp(tr.o, frame, 100);
    var sk = evalProp(tr.sk, frame, 0);
    var sa = evalProp(tr.sa, frame, 0);

    ctx.translate(p[0] || 0, p[1] || 0);
    if (r) ctx.rotate((r * Math.PI) / 180);
    if (sk) {
      var saRad = (sa * Math.PI) / 180;
      var skRad = Math.tan((-sk * Math.PI) / 180);
      ctx.rotate(-saRad);
      ctx.transform(1, 0, skRad, 1, 0, 0);
      ctx.rotate(saRad);
    }
    var sx = (s[0] !== undefined ? s[0] : 100) / 100;
    var sy = (s[1] !== undefined ? s[1] : 100) / 100;
    ctx.scale(sx, sy);
    ctx.translate(-(a[0] || 0), -(a[1] || 0));
    return clamp((typeof o === "number" ? o : 100) / 100, 0, 1);
  }

  function buildEllipseBeziers(cx, cy, rx, ry, reverse) {
    var k = 0.5522847498;
    var kx = rx * k;
    var ky = ry * k;
    if (reverse) {
      return {
        c: true,
        v: [[cx, cy - ry], [cx - rx, cy], [cx, cy + ry], [cx + rx, cy]],
        i: [[kx, 0], [0, -ky], [-kx, 0], [0, ky]],
        o: [[-kx, 0], [0, ky], [kx, 0], [0, -ky]]
      };
    }
    return {
      c: true,
      v: [[cx, cy - ry], [cx + rx, cy], [cx, cy + ry], [cx - rx, cy]],
      i: [[-kx, 0], [0, -ky], [kx, 0], [0, ky]],
      o: [[kx, 0], [0, ky], [-kx, 0], [0, -ky]]
    };
  }

  function buildRectBeziers(cx, cy, w, h, roundRadius) {
    var hw = w * 0.5;
    var hh = h * 0.5;
    var r = clamp(roundRadius || 0, 0, Math.min(Math.abs(hw), Math.abs(hh)));
    if (r <= 0.01) {
      return {
        c: true,
        v: [[cx + hw, cy - hh], [cx + hw, cy + hh], [cx - hw, cy + hh], [cx - hw, cy - hh]],
        i: [[0, 0], [0, 0], [0, 0], [0, 0]],
        o: [[0, 0], [0, 0], [0, 0], [0, 0]]
      };
    }
    var kr = r * 0.5522847498;
    return {
      c: true,
      v: [
        [cx + hw - r, cy - hh], [cx + hw, cy - hh + r],
        [cx + hw, cy + hh - r], [cx + hw - r, cy + hh],
        [cx - hw + r, cy + hh], [cx - hw, cy + hh - r],
        [cx - hw, cy - hh + r], [cx - hw + r, cy - hh]
      ],
      o: [[kr, 0], [0, 0], [0, kr], [0, 0], [-kr, 0], [0, 0], [0, -kr], [0, 0]],
      i: [[0, 0], [0, -kr], [0, 0], [kr, 0], [0, 0], [0, kr], [0, 0], [-kr, 0]]
    };
  }

  function buildPolyStarBeziers(item, frame) {
    var isStar = item.sy === 1;
    var pts = Math.max(3, Math.round(evalProp(item.pt, frame, 5)));
    var p = evalProp(item.p, frame, [0, 0]);
    var rot = (evalProp(item.r, frame, 0) - 90) * Math.PI / 180;
    var or = evalProp(item.or, frame, 50);
    var ir = evalProp(item.ir, frame, 25);
    var totalPts = isStar ? pts * 2 : pts;
    var v = [], iArr = [], oArr = [];
    for (var n = 0; n < totalPts; n++) {
      var ang = rot + (n / totalPts) * Math.PI * 2;
      var rad = (isStar && n % 2 === 1) ? ir : or;
      v.push([p[0] + Math.cos(ang) * rad, p[1] + Math.sin(ang) * rad]);
      iArr.push([0, 0]);
      oArr.push([0, 0]);
    }
    return { c: true, v: v, i: iArr, o: oArr };
  }

  function sampleBezierSegment(p0, c1, c2, p3, steps) {
    var pts = [];
    for (var s = 0; s <= steps; s++) {
      var t = s / steps;
      var inv = 1 - t;
      var x = inv * inv * inv * p0[0] + 3 * inv * inv * t * c1[0] + 3 * inv * t * t * c2[0] + t * t * t * p3[0];
      var y = inv * inv * inv * p0[1] + 3 * inv * inv * t * c1[1] + 3 * inv * t * t * c2[1] + t * t * t * p3[1];
      pts.push([x, y]);
    }
    return pts;
  }

  function flattenBezierPath(bp) {
    var v = bp.v;
    if (!v || v.length === 0) return [];
    var segCount = bp.c ? v.length : v.length - 1;
    var poly = [];
    for (var idx = 0; idx < segCount; idx++) {
      var next = (idx + 1) % v.length;
      var p0 = v[idx];
      var p3 = v[next];
      var o = bp.o[idx] || [0, 0];
      var i = bp.i[next] || [0, 0];
      var c1 = [p0[0] + o[0], p0[1] + o[1]];
      var c2 = [p3[0] + i[0], p3[1] + i[1]];
      var isStraight = (Math.abs(o[0]) < 1e-4 && Math.abs(o[1]) < 1e-4 && Math.abs(i[0]) < 1e-4 && Math.abs(i[1]) < 1e-4);
      var sampled = sampleBezierSegment(p0, c1, c2, p3, isStraight ? 1 : 12);
      for (var s = 0; s < sampled.length; s++) {
        if (poly.length === 0 || s > 0) poly.push(sampled[s]);
      }
    }
    return poly;
  }

  function traceTrimmedPoly(ctx, poly, startNorm, endNorm, closed) {
    if (poly.length < 2) return;
    var segLens = new Array(poly.length - 1);
    var totalLen = 0;
    for (var i = 0; i < poly.length - 1; i++) {
      var dx = poly[i + 1][0] - poly[i][0];
      var dy = poly[i + 1][1] - poly[i][1];
      var l = Math.hypot(dx, dy);
      segLens[i] = l;
      totalLen += l;
    }
    if (totalLen < 1e-5) return;

    function drawRange(rStart, rEnd) {
      var d0 = rStart * totalLen;
      var d1 = rEnd * totalLen;
      if (d1 <= d0 + 1e-4) return;
      var acc = 0;
      var started = false;
      for (var i = 0; i < segLens.length; i++) {
        var sl = segLens[i];
        var nextAcc = acc + sl;
        if (nextAcc >= d0 && acc <= d1 && sl > 1e-6) {
          var tA = clamp((d0 - acc) / sl, 0, 1);
          var tB = clamp((d1 - acc) / sl, 0, 1);
          var ax = poly[i][0] + (poly[i + 1][0] - poly[i][0]) * tA;
          var ay = poly[i][1] + (poly[i + 1][1] - poly[i][1]) * tA;
          var bx = poly[i][0] + (poly[i + 1][0] - poly[i][0]) * tB;
          var by = poly[i][1] + (poly[i + 1][1] - poly[i][1]) * tB;
          if (!started) {
            ctx.moveTo(ax, ay);
            started = true;
          }
          ctx.lineTo(bx, by);
        }
        acc = nextAcc;
      }
    }

    if (endNorm <= 1) {
      drawRange(startNorm, endNorm);
    } else {
      drawRange(startNorm, 1);
      drawRange(0, endNorm - 1);
    }
    if (closed && startNorm <= 0.001 && endNorm >= 0.999) {
      ctx.closePath();
    }
  }

  function traceBezierPaths(ctx, paths, trimState) {
    ctx.beginPath();
    for (var pIdx = 0; pIdx < paths.length; pIdx++) {
      var bp = paths[pIdx];
      if (!bp || !bp.v || bp.v.length === 0) continue;

      if (trimState) {
        var poly = flattenBezierPath(bp);
        var s = trimState.start;
        var e = trimState.end;
        if (Math.abs(e - s) < 1e-4) continue;
        var lo = Math.min(s, e);
        var hi = Math.max(s, e);
        var span = hi - lo;
        if (span < 0.999) {
          var sMod = ((lo + trimState.offset) % 1 + 1) % 1;
          traceTrimmedPoly(ctx, poly, sMod, sMod + span, bp.c);
          continue;
        }
      }

      var v = bp.v;
      ctx.moveTo(v[0][0], v[0][1]);
      var segs = bp.c ? v.length : v.length - 1;
      for (var k = 0; k < segs; k++) {
        var next = (k + 1) % v.length;
        var p0 = v[k];
        var p3 = v[next];
        var outT = bp.o[k] || [0, 0];
        var inT = bp.i[next] || [0, 0];
        if (Math.abs(outT[0]) < 1e-4 && Math.abs(outT[1]) < 1e-4 && Math.abs(inT[0]) < 1e-4 && Math.abs(inT[1]) < 1e-4) {
          ctx.lineTo(p3[0], p3[1]);
        } else {
          ctx.bezierCurveTo(
            p0[0] + outT[0], p0[1] + outT[1],
            p3[0] + inT[0], p3[1] + inT[1],
            p3[0], p3[1]
          );
        }
      }
      if (bp.c) ctx.closePath();
    }
  }

  function createCanvasGradient(ctx, item, frame) {
    var sp = evalProp(item.s, frame, [0, 0]);
    var ep = evalProp(item.e, frame, [100, 0]);
    var grad;
    if (item.t === 2) {
      var r = Math.hypot((ep[0] || 0) - (sp[0] || 0), (ep[1] || 0) - (sp[1] || 0));
      grad = ctx.createRadialGradient(sp[0] || 0, sp[1] || 0, 0, sp[0] || 0, sp[1] || 0, Math.max(1, r));
    } else {
      grad = ctx.createLinearGradient(sp[0] || 0, sp[1] || 0, ep[0] || 0, ep[1] || 0);
    }

    var gObj = item.g || {};
    var count = gObj.p || 0;
    var stops = evalProp(gObj.k, frame, []);
    if (!Array.isArray(stops) || stops.length < count * 4 || count <= 0) return null;

    var alphaStart = count * 4;
    var hasAlphaStops = stops.length >= alphaStart + 2;
    for (var s = 0; s < count; s++) {
      var pos = clamp(stops[s * 4], 0, 1);
      var r = clamp(Math.round(stops[s * 4 + 1] * 255), 0, 255);
      var g = clamp(Math.round(stops[s * 4 + 2] * 255), 0, 255);
      var b = clamp(Math.round(stops[s * 4 + 3] * 255), 0, 255);
      var a = 1;
      if (hasAlphaStops && alphaStart + s * 2 + 1 < stops.length) {
        a = clamp(stops[alphaStart + s * 2 + 1], 0, 1);
      }
      grad.addColorStop(pos, "rgba(" + r + "," + g + "," + b + "," + a.toFixed(4) + ")");
    }
    return grad;
  }

  function renderShapeItems(ctx, items, frame, inheritedTrim) {
    if (!Array.isArray(items) || items.length === 0) return;

    var trItem = null;
    var localTrim = inheritedTrim;
    var repeater = null;
    for (var idx = 0; idx < items.length; idx++) {
      var it = items[idx];
      if (!it || it.hd) continue;
      if (it.ty === "tr") trItem = it;
      else if (it.ty === "rp") repeater = it;
      else if (it.ty === "tm") {
        var ts = Number(evalProp(it.s, frame, 0)) / 100;
        var te = Number(evalProp(it.e, frame, 100)) / 100;
        var to = Number(evalProp(it.o, frame, 0)) / 360;
        localTrim = { start: ts, end: te, offset: to };
      }
    }

    var repeatCopies = 1;
    var repeatOffset = 0;
    var repeatTr = null;
    if (repeater) {
      repeatCopies = Math.max(0, Math.round(evalProp(repeater.c, frame, 1)));
      repeatOffset = Number(evalProp(repeater.o, frame, 0));
      repeatTr = repeater.tr;
    }

    for (var rep = 0; rep < repeatCopies; rep++) {
      ctx.save();
      var groupAlpha = 1;
      if (repeatTr) {
        var rIdx = rep + repeatOffset;
        var rp = evalPosition(repeatTr.p, frame);
        var ra = evalProp(repeatTr.a, frame, [0, 0]);
        var rs = evalProp(repeatTr.s, frame, [100, 100]);
        var rr = evalProp(repeatTr.r, frame, 0);
        var so = evalProp(repeatTr.so, frame, 100) / 100;
        var eo = evalProp(repeatTr.eo, frame, 100) / 100;
        var frac = repeatCopies > 1 ? rep / (repeatCopies - 1) : 0;
        groupAlpha *= (so + (eo - so) * frac);
        ctx.translate((rp[0] || 0) * rIdx, (rp[1] || 0) * rIdx);
        if (rr) ctx.rotate((rr * rIdx * Math.PI) / 180);
        if (rs && (rs[0] !== 100 || rs[1] !== 100)) {
          ctx.translate(ra[0] || 0, ra[1] || 0);
          ctx.scale(Math.pow((rs[0] || 100) / 100, rIdx), Math.pow((rs[1] || 100) / 100, rIdx));
          ctx.translate(-(ra[0] || 0), -(ra[1] || 0));
        }
      }
      if (trItem) {
        groupAlpha *= applyTransform(ctx, trItem, frame);
      }
      if (groupAlpha <= 0.001) {
        ctx.restore();
        continue;
      }
      ctx.globalAlpha *= groupAlpha;

      // Render in Lottie reverse stack order: child groups & shapes populate current path list,
      // while fills/strokes draw all shapes declared before them in the group.
      for (var j = items.length - 1; j >= 0; j--) {
        var sub = items[j];
        if (!sub || sub.hd || sub.ty === "tr" || sub.ty === "tm" || sub.ty === "rp") continue;
        if (sub.ty === "gr") {
          renderShapeItems(ctx, sub.it, frame, localTrim);
        }
      }

      var paths = [];
      for (var p = 0; p < items.length; p++) {
        var item = items[p];
        if (!item || item.hd) continue;
        if (item.ty === "sh") {
          var shVal = evalProp(item.ks, frame, null);
          var bp = Array.isArray(shVal) ? shVal[0] : shVal;
          if (bp && bp.v) paths.push(bp);
        } else if (item.ty === "el") {
          var es = evalProp(item.s, frame, [100, 100]);
          var ep = evalProp(item.p, frame, [0, 0]);
          paths.push(buildEllipseBeziers(ep[0] || 0, ep[1] || 0, (es[0] || 0) * 0.5, (es[1] || 0) * 0.5, item.d === 3));
        } else if (item.ty === "rc") {
          var rs2 = evalProp(item.s, frame, [100, 100]);
          var rp2 = evalProp(item.p, frame, [0, 0]);
          var rr2 = evalProp(item.r, frame, 0);
          paths.push(buildRectBeziers(rp2[0] || 0, rp2[1] || 0, rs2[0] || 0, rs2[1] || 0, rr2));
        } else if (item.ty === "sr") {
          paths.push(buildPolyStarBeziers(item, frame));
        } else if ((item.ty === "fl" || item.ty === "gf") && paths.length > 0) {
          var flOp = clamp(Number(evalProp(item.o, frame, 100)) / 100, 0, 1);
          if (flOp > 0.001) {
            ctx.save();
            ctx.globalAlpha *= flOp;
            traceBezierPaths(ctx, paths, null);
            if (item.ty === "fl") {
              ctx.fillStyle = lottieColorToCss(evalProp(item.c, frame, [0, 0, 0, 1]));
            } else {
              var gFill = createCanvasGradient(ctx, item, frame);
              if (gFill) ctx.fillStyle = gFill;
            }
            ctx.fill(item.r === 2 ? "evenodd" : "nonzero");
            ctx.restore();
          }
        } else if ((item.ty === "st" || item.ty === "gs") && paths.length > 0) {
          var stOp = clamp(Number(evalProp(item.o, frame, 100)) / 100, 0, 1);
          var stW = Number(evalProp(item.w, frame, 1));
          if (stOp > 0.001 && stW > 0.01) {
            ctx.save();
            ctx.globalAlpha *= stOp;
            ctx.lineWidth = stW;
            ctx.lineCap = item.lc === 2 ? "round" : (item.lc === 3 ? "square" : "butt");
            ctx.lineJoin = item.lj === 2 ? "round" : (item.lj === 3 ? "bevel" : "miter");
            if (item.ml) ctx.miterLimit = item.ml;
            if (Array.isArray(item.d) && item.d.length > 0 && ctx.setLineDash) {
              var dashArr = [];
              var dashOff = 0;
              for (var di = 0; di < item.d.length; di++) {
                var dObj = item.d[di];
                var dVal = Number(evalProp(dObj.v, frame, 0));
                if (dObj.n === "o") dashOff = dVal;
                else dashArr.push(dVal);
              }
              if (dashArr.length > 0) {
                ctx.setLineDash(dashArr);
                ctx.lineDashOffset = dashOff;
              }
            }
            traceBezierPaths(ctx, paths, localTrim);
            if (item.ty === "st") {
              ctx.strokeStyle = lottieColorToCss(evalProp(item.c, frame, [0, 0, 0, 1]));
            } else {
              var gStroke = createCanvasGradient(ctx, item, frame);
              if (gStroke) ctx.strokeStyle = gStroke;
            }
            ctx.stroke();
            ctx.restore();
          }
        }
      }
      ctx.restore();
    }
  }

  function applyLayerHierarchyTransform(ctx, layer, byInd, frame, visited) {
    if (!layer) return 1;
    if (layer.parent !== undefined && layer.parent !== null) {
      var parentLayer = byInd[layer.parent];
      if (parentLayer && !visited[parentLayer.ind]) {
        visited[parentLayer.ind] = true;
        applyLayerHierarchyTransform(ctx, parentLayer, byInd, frame, visited);
      }
    }
    return applyTransform(ctx, layer.ks, frame);
  }

  function renderComposition(ctx, layers, assetsById, compW, compH, frame, loadedImages) {
    if (!Array.isArray(layers)) return;
    var byInd = {};
    for (var i = 0; i < layers.length; i++) {
      if (layers[i] && layers[i].ind !== undefined) {
        byInd[layers[i].ind] = layers[i];
      }
    }

    // Lottie renders layers bottom-to-top (end of array -> index 0)
    for (var idx = layers.length - 1; idx >= 0; idx--) {
      var layer = layers[idx];
      if (!layer || layer.hd) continue;
      var ip = layer.ip ?? 0;
      var op = layer.op ?? 999999;
      if (frame < ip || frame >= op) continue;

      var sr = layer.sr || 1;
      var st = layer.st || 0;
      var localFrame = (frame - st) / sr;

      ctx.save();
      var visited = {};
      if (layer.ind !== undefined) visited[layer.ind] = true;
      var alpha = applyLayerHierarchyTransform(ctx, layer, byInd, frame, visited);
      if (alpha <= 0.001) {
        ctx.restore();
        continue;
      }
      ctx.globalAlpha *= alpha;

      if (layer.ty === 4) {
        renderShapeItems(ctx, layer.shapes, localFrame, null);
      } else if (layer.ty === 1) {
        ctx.fillStyle = layer.sc || "#000000";
        ctx.fillRect(0, 0, layer.sw || compW, layer.sh || compH);
      } else if (layer.ty === 0 && layer.refId && assetsById[layer.refId]) {
        var precomp = assetsById[layer.refId];
        if (Array.isArray(precomp.layers)) {
          ctx.beginPath();
          ctx.rect(0, 0, layer.w || compW, layer.h || compH);
          ctx.clip();
          renderComposition(ctx, precomp.layers, assetsById, layer.w || compW, layer.h || compH, localFrame, loadedImages);
        }
      } else if (layer.ty === 2 && layer.refId && loadedImages[layer.refId]) {
        var img = loadedImages[layer.refId];
        if (img.complete && img.naturalWidth > 0) {
          ctx.drawImage(img, 0, 0);
        }
      } else if (layer.ty === 5 && layer.t && layer.t.d && layer.t.d.k && layer.t.d.k[0]) {
        var doc = layer.t.d.k[0].s;
        if (doc && doc.t) {
          ctx.fillStyle = lottieColorToCss(doc.fc || [1, 1, 1, 1]);
          ctx.font = (doc.s || 24) + "px " + (doc.f || "sans-serif");
          ctx.textAlign = doc.j === 2 ? "center" : (doc.j === 1 ? "right" : "left");
          ctx.fillText(String(doc.t), 0, 0);
        }
      }

      ctx.restore();
    }
  }

  function LottiePlayer(data) {
    if (!data || !Array.isArray(data.layers)) {
      throw new Error("Format Lottie JSON tidak valid (properti 'layers' tidak ditemukan).");
    }
    this.data = data;
    this.w = Number(data.w) || 500;
    this.h = Number(data.h) || 500;
    this.fr = Number(data.fr) || 30;
    this.ip = Number(data.ip) || 0;
    this.op = Number(data.op) || (this.ip + 90);
    this.span = Math.max(1, this.op - this.ip);
    this.cycleSec = this.span / Math.max(1, this.fr);
    this.name = data.nm || "Lottie";

    this.assetsById = {};
    this.loadedImages = {};
    if (Array.isArray(data.assets)) {
      for (var i = 0; i < data.assets.length; i++) {
        var asset = data.assets[i];
        if (asset && asset.id) {
          this.assetsById[asset.id] = asset;
          if (asset.p && asset.e === 1 && typeof asset.p === "string" && asset.p.indexOf("data:") === 0) {
            var img = new Image();
            img.src = asset.p;
            this.loadedImages[asset.id] = img;
          }
        }
      }
    }
  }

  LottiePlayer.prototype.renderAtTime = function (ctx, canvasW, canvasH, timeSec, bgColor) {
    ctx.save();
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.globalAlpha = 1;
    ctx.fillStyle = bgColor || "#FFFFFF";
    ctx.fillRect(0, 0, canvasW, canvasH);

    var scale = Math.min(canvasW / this.w, canvasH / this.h);
    var drawW = this.w * scale;
    var drawH = this.h * scale;
    var offX = (canvasW - drawW) * 0.5;
    var offY = (canvasH - drawH) * 0.5;

    ctx.beginPath();
    ctx.rect(offX, offY, drawW, drawH);
    ctx.clip();

    ctx.translate(offX, offY);
    ctx.scale(scale, scale);

    var lottieFrame = this.ip + (((timeSec * this.fr) % this.span + this.span) % this.span);
    renderComposition(ctx, this.data.layers, this.assetsById, this.w, this.h, lottieFrame, this.loadedImages);
    ctx.restore();
  };

  global.StudiawLottie = {
    LottiePlayer: LottiePlayer
  };
})(window);
