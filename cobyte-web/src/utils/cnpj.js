export function normalizarCnpj(valor) {
  return String(valor || '').replace(/[./\s-]/g, '').toUpperCase();
}
export function cnpjCompleto(valor) {
  return /^[A-Z0-9]{12}[0-9]{2}$/.test(normalizarCnpj(valor));
}
