(function () {
    "use strict";

    const apiUrl = "/api/tipo-cambio";
    let ratesPromise = null;

    async function getRates() {
        if (!ratesPromise) {
            ratesPromise = fetch(apiUrl, { headers: { "Accept": "application/json" } })
                .then(async response => {
                    const body = await response.json().catch(() => ({}));
                    if (!response.ok) {
                        throw new Error(body.error || "No se pudo consultar el tipo de cambio.");
                    }
                    if (!Number.isFinite(Number(body.compra)) || !Number.isFinite(Number(body.venta))
                            || Number(body.compra) <= 0 || Number(body.venta) <= 0) {
                        throw new Error("La respuesta del servicio de cambio no contiene valores válidos.");
                    }
                    return body;
                })
                .catch(error => {
                    ratesPromise = null;
                    throw error;
                });
        }
        return ratesPromise;
    }

    // Conversor de la página /tipo-cambio. Los cálculos no modifican importes guardados.
    const converter = document.getElementById("fxConverter");
    if (converter) {
        const compra = Number(converter.dataset.compra);
        const venta = Number(converter.dataset.venta);
        const direction = document.getElementById("fxDirection");
        const amount = document.getElementById("fxAmount");
        const sourceSymbol = document.getElementById("fxSourceSymbol");
        const result = document.getElementById("fxResult");
        const rateUsed = document.getElementById("fxRateUsed");
        const swap = document.getElementById("fxSwap");
        const clear = document.getElementById("fxClear");

        const formatMoney = (value, currency) => new Intl.NumberFormat("es-PE", {
            style: "currency", currency, minimumFractionDigits: 2, maximumFractionDigits: 2
        }).format(value);

        function updateConversion() {
            const raw = amount.value.trim();
            const value = Number(raw);
            const usdToPen = direction.value === "USD_PEN";
            sourceSymbol.textContent = usdToPen ? "US$" : "S/";

            if (raw === "" || !Number.isFinite(value) || value < 0) {
                result.textContent = "Ingresa un importe válido";
                rateUsed.textContent = "El importe debe ser un número igual o mayor que cero.";
                return;
            }

            const output = usdToPen ? value * compra : value / venta;
            result.textContent = formatMoney(output, usdToPen ? "PEN" : "USD");
            rateUsed.textContent = usdToPen
                ? `Se utiliza compra: S/ ${compra.toFixed(3)} por cada USD.`
                : `Se utiliza venta: S/ ${venta.toFixed(3)} por cada USD.`;
        }

        direction.addEventListener("change", updateConversion);
        amount.addEventListener("input", updateConversion);
        swap.addEventListener("click", () => {
            direction.value = direction.value === "USD_PEN" ? "PEN_USD" : "USD_PEN";
            updateConversion();
        });
        clear.addEventListener("click", () => {
            amount.value = "";
            updateConversion();
            amount.focus();
        });
        updateConversion();
    }

    // Equivalencia USD en fichas del catálogo y detalle. La consulta se hace solo al pedirla.
    document.querySelectorAll("[data-usd-equivalent]").forEach(button => {
        button.addEventListener("click", async () => {
            const output = button.parentElement.querySelector("[data-usd-result]");
            const soles = Number(button.dataset.pen);
            if (!output || !Number.isFinite(soles) || soles < 0) return;

            button.disabled = true;
            const originalText = button.textContent;
            button.textContent = "Calculando…";
            try {
                const rates = await getRates();
                // Para estimar cuántos USD se necesitarían para comprar ese importe en PEN,
                // se usa el tipo de venta (PEN / venta).
                const dollars = soles / Number(rates.venta);
                output.textContent = `≈ ${new Intl.NumberFormat("en-US", {
                    style: "currency", currency: "USD", minimumFractionDigits: 2, maximumFractionDigits: 2
                }).format(dollars)} · referencia ${rates.fecha || "SUNAT"}`;
                output.classList.remove("d-none");
                button.textContent = "Actualizar equivalencia";
            } catch (error) {
                output.textContent = error.message || "Equivalencia no disponible por el momento.";
                output.classList.remove("d-none");
                button.textContent = originalText;
            } finally {
                button.disabled = false;
            }
        });
    });
})();
