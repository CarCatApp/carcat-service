(function () {
  var root = document.querySelector("[data-branch-picker]");
  if (!root) return;
  var button = root.querySelector(".branch-picker-btn");
  var panel = root.querySelector(".branch-picker-panel");
  var search = root.querySelector(".branch-picker-search");
  var form = root.closest("form");

  function boxes(group) {
    return Array.prototype.slice.call(group.querySelectorAll('input[name="branchIds"]'));
  }

  function label() {
    var checked = root.querySelectorAll('input[name="branchIds"]:checked');
    if (!checked.length) {
      button.textContent = "Bütün filiallar";
      return;
    }
    if (checked.length === 1) {
      var text = checked[0].parentElement.querySelector("span");
      button.textContent = text ? text.textContent : "1 filial";
      return;
    }
    button.textContent = checked.length + " filial";
  }

  function syncPartner(group) {
    var all = group.querySelector("[data-partner-all]");
    var items = boxes(group);
    var on = items.filter(function (box) { return box.checked; }).length;
    all.checked = items.length > 0 && on === items.length;
    all.indeterminate = on > 0 && on < items.length;
  }

  function open(next) {
    panel.hidden = !next;
    button.setAttribute("aria-expanded", next ? "true" : "false");
    if (next) search.focus();
  }

  button.addEventListener("click", function () {
    open(panel.hidden);
  });

  document.addEventListener("click", function (event) {
    if (!root.contains(event.target)) open(false);
  });

  document.addEventListener("keydown", function (event) {
    if (event.key === "Escape") open(false);
  });

  root.querySelectorAll(".branch-picker-group").forEach(function (group) {
    syncPartner(group);
    group.querySelector("[data-partner-all]").addEventListener("change", function (event) {
      boxes(group).forEach(function (box) { box.checked = event.target.checked; });
      label();
    });
    boxes(group).forEach(function (box) {
      box.addEventListener("change", function () {
        syncPartner(group);
        label();
      });
    });
  });

  search.addEventListener("input", function () {
    var q = search.value.trim().toLowerCase();
    root.querySelectorAll(".branch-picker-group").forEach(function (group) {
      var any = false;
      group.querySelectorAll(".branch-picker-branch").forEach(function (row) {
        var hay = (row.getAttribute("data-search") || "").toLowerCase();
        var show = !q || hay.indexOf(q) !== -1;
        row.hidden = !show;
        if (show) any = true;
      });
      var partnerHay = (group.getAttribute("data-search") || "").toLowerCase();
      group.hidden = q && !any && partnerHay.indexOf(q) === -1;
    });
  });

  if (form) {
    form.addEventListener("submit", function () {
      root.querySelectorAll(".branch-picker-branch").forEach(function (row) { row.hidden = false; });
    });
    var clear = form.querySelector("[data-ops-clear]");
    if (clear) {
      clear.addEventListener("click", function () {
        localStorage.removeItem("carland-ops:" + location.pathname);
      });
    }
  }

  label();
})();
