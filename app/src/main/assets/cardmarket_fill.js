// Injecté dans les pages Cardmarket. ITEM est remplacé par les données de la carte en cours.
// Renvoie un statut : "filled", "navigating", "choose", "login", "notfound", "nosell".
(function () {
  var ITEM = __ITEM__;

  function norm(s) {
    return (s || "").normalize("NFD").replace(/[̀-ͯ]/g, "").toLowerCase();
  }
  function fire(el) {
    ["input", "change", "blur"].forEach(function (t) {
      el.dispatchEvent(new Event(t, { bubbles: true }));
    });
  }
  function visible(el) {
    return !!(el.offsetWidth || el.offsetHeight || el.getClientRects().length);
  }
  function byName(re, tag) {
    var els = Array.prototype.slice.call(document.querySelectorAll(tag || "input,select,textarea"));
    return els.filter(function (e) {
      return re.test((e.name || "") + " " + (e.id || ""));
    });
  }
  function pickOption(sel, tests) {
    for (var i = 0; i < sel.options.length; i++) {
      var o = sel.options[i];
      var v = norm(o.value), t = norm(o.text);
      for (var j = 0; j < tests.length; j++) {
        var x = norm(String(tests[j]));
        if (v === x || t === x || t.indexOf(x) === 0) {
          sel.selectedIndex = i;
          fire(sel);
          return true;
        }
      }
    }
    return false;
  }

  // 1. Page de connexion
  var bodyText = (document.body && document.body.innerText) || "";
  if ((document.querySelector("input[type=password]") && !byName(/price/i).length) ||
      (bodyText.length < 400 && /log ?in|connect/i.test(bodyText))) {
    return "login";
  }

  // 2. Formulaire de vente (page produit, connecté)
  function findSellForm() {
    var prices = byName(/price/i, "input").filter(function (e) {
      return !/min|max|from|filter/i.test(e.name + e.id);
    });
    if (!prices.length) return null;
    return prices[0].form || prices[0].closest("form") || document;
  }
  var form = findSellForm();
  if (!form) {
    // Le formulaire est peut-être replié : on ouvre le panneau « Vendre » (pas un bouton d'envoi).
    var toggles = Array.prototype.slice.call(
      document.querySelectorAll("[data-bs-toggle='collapse'],[data-toggle='collapse'],a[href^='#']")
    );
    var t = toggles.filter(function (e) {
      return /vend|sell|verkauf|vendi|vender/i.test(e.textContent) && e.type !== "submit";
    })[0];
    if (t && !window.__pokescanOpened) {
      window.__pokescanOpened = true;
      t.click();
      return "retry";
    }
  }
  if (form) {
    var q = function (re, tag) {
      return Array.prototype.slice.call(form.querySelectorAll(tag || "input,select,textarea")).filter(function (e) {
        return re.test((e.name || "") + " " + (e.id || ""));
      });
    };
    var ok = [];
    var lang = q(/lang/i, "select")[0];
    if (lang && pickOption(lang, [ITEM.cmLangId, ITEM.langLabel, ITEM.langLabelEn])) ok.push("langue");
    var cond = q(/condition/i, "select")[0];
    if (cond && pickOption(cond, [ITEM.condition, ITEM.conditionLong])) ok.push("état");
    var amount = q(/amount|quantit|count/i, "input")[0];
    if (amount) { amount.value = ITEM.quantity; fire(amount); ok.push("quantité"); }
    var price = q(/price/i, "input").filter(function (e) { return !/min|max|from/i.test(e.name + e.id); })[0];
    if (price) {
      price.value = price.type === "number" ? ITEM.price.toFixed(2) : ITEM.price.toFixed(2).replace(".", ITEM.decimalSep);
      fire(price);
      ok.push("prix");
    }
    var rev = q(/reverse/i, "input")[0];
    if (rev && rev.type === "checkbox") {
      if (rev.checked !== ITEM.reverse) { rev.click(); }
      ok.push("reverse");
    }
    var firstEd = q(/first/i, "input")[0];
    if (firstEd && firstEd.type === "checkbox" && firstEd.checked) { firstEd.click(); }

    // Prévenir l'app quand l'utilisateur valide le formulaire.
    var f = price && (price.form || price.closest("form"));
    if (f && !f.__pokescan) {
      f.__pokescan = true;
      f.addEventListener("submit", function () {
        try { PokeScan.submitted(); } catch (e) {}
      });
    }
    var target = price || amount || cond;
    if (target) {
      target.scrollIntoView({ block: "center" });
      (f || target).style.outline = "3px solid #16a34a";
    }
    return "filled:" + ok.join(",");
  }

  // 3. Page de résultats de recherche : choisir la bonne carte (nom + numéro)
  var links = Array.prototype.slice.call(document.querySelectorAll("a[href*='/Products/Singles/']"));
  if (links.length) {
    var num = String(parseInt(ITEM.number, 10));
    var name = norm(ITEM.enName);
    var scored = links.map(function (a) {
      var row = a.closest("tr,.row,article,li,div") || a;
      var txt = norm(a.textContent + " " + row.textContent);
      var s = 0;
      if (txt.indexOf(name) >= 0) s += 2;
      if (new RegExp("[\\s(]0*" + num + "\\)").test(txt) || new RegExp("\\b0*" + num + "\\b").test(norm(a.textContent))) s += 3;
      if (ITEM.enSet && txt.indexOf(norm(ITEM.enSet)) >= 0) s += 1;
      return { a: a, s: s };
    }).filter(function (x) { return x.s >= 3; });
    var seen = {};
    scored = scored.filter(function (x) {
      var h = x.a.href.split("?")[0];
      if (seen[h]) return false;
      seen[h] = 1;
      return true;
    });
    scored.sort(function (x, y) { return y.s - x.s; });
    if (scored.length === 1 || (scored.length > 1 && scored[0].s > scored[1].s)) {
      var href = scored[0].a.href.split("?")[0];
      window.location.href = href + "?language=" + ITEM.cmLangId;
      return "navigating";
    }
    scored.forEach(function (x) { x.a.style.outline = "3px solid #f59e0b"; });
    return scored.length ? "choose" : "notfound";
  }

  // 4. Page produit sans formulaire de vente
  if (/\/Products\/Singles\//.test(location.pathname)) return "nosell";
  return "notfound";
})();
