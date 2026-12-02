export const LIMITE_EVIDENCIAS = 10 * 1024 * 1024;

export function adicionarEvidencias(atuais, novos, bytesExtras = 0, maxArquivos = Infinity) {
  const arquivos = [...atuais, ...novos];
  if (arquivos.length > maxArquivos) throw new Error(`Envie no máximo ${maxArquivos} arquivos.`);
  for (const arquivo of novos) {
    if (!/\.(png|jpe?g|webp|pdf)$/i.test(arquivo.name)) throw new Error('Formato não permitido. Use PNG, JPG, WEBP ou PDF.');
    if (!Number.isFinite(arquivo.size) || arquivo.size <= 0) throw new Error('Não é permitido enviar arquivos vazios.');
    if (arquivo.size > LIMITE_EVIDENCIAS) throw new Error(`O arquivo "${arquivo.name}" ultrapassa o limite de 10 MB.`);
  }
  if (arquivos.reduce((total, a) => total + a.size, bytesExtras) > LIMITE_EVIDENCIAS)
    throw new Error('A soma das evidências e do áudio deve ser de até 10 MB.');
  return arquivos;
}

export function validarResolucao(descricao, arquivos) {
  const texto = String(descricao || '').trim();
  if (texto.length < 10 || texto.length > 4000) throw new Error('Descreva o que foi feito entre 10 e 4000 caracteres.');
  if (!arquivos?.length) throw new Error('Anexe pelo menos um arquivo como evidência da resolução.');
  adicionarEvidencias([], arquivos, 0, 10);
  return texto;
}

export function validarPaginaResolucoes(dados) {
  if (!dados || !Array.isArray(dados.content) || !Number.isInteger(dados.totalPages) || dados.totalPages < 0
      || !Number.isInteger(dados.totalElements) || dados.totalElements < 0 || !dados.content.every(r => r && Number.isInteger(r.id)
        && typeof r.descricao === 'string' && typeof r.tecnicoNome === 'string' && typeof r.registradoEm === 'string'
        && Array.isArray(r.anexos) && r.anexos.every(a => a && Number.isInteger(a.id) && typeof a.nomeArquivo === 'string'))) {
    throw new Error('Não foi possível interpretar as evidências de resolução. Tente novamente.');
  }
  return dados;
}
