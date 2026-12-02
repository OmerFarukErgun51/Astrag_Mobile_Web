// SDK clearStorage only deletes root objects. Our fixtures are nested directories.
export async function clearStorage(env) {
  await env.withSecurityRulesDisabled(async context => {
    const removeTree = async directory => {
      const { items, prefixes } = await directory.listAll();
      await Promise.all(items.map(item => item.delete()));
      await Promise.all(prefixes.map(removeTree));
    };
    await removeTree(context.storage().ref());
  });
}
