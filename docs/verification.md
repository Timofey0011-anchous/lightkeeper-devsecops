# Проверка локального результата

Из каталога проекта выполнить:

```bash
git status --short
git rev-list --count main
git ls-remote --heads origin
git log --all --merges --oneline
git log --graph --oneline --all --decorate
git diff --check
git fsck --full
```

У чистой копии вывод `git status --short` пустой. В истории `main` должно быть
не меньше шести коммитов. В выводе `git ls-remote --heads origin` видны
пять веток этой работы и отдельная ветка следующей практики `final-project`.
Точки слияния в основной ветке покажет `git log main --first-parent --merges --oneline`.

Для доказательства конфликта:

```bash
git show --remerge-diff ':/fix: разрешить конфликт'
```

На [графе GitHub Network](https://github.com/Timofey0011-anchous/lightkeeper-devsecops/network)
видно, где ветки каталога, API и описания проекта сходятся с основной линией.
Локальный граф не является скриншотом GitHub Network.
