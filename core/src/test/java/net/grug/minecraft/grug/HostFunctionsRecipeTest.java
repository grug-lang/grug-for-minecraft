package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Covers the decisions behind the recipe index, which a Java test can drive without the game's
 * adapter: which indexes are refused, which value names are drawn, and what a loader that answers
 * no title for a category it counted is reported as.
 */
class HostFunctionsRecipeTest {

    @Test
    void aWholeIndexFromZeroUpToTheCountIsAccepted() {
        assertNull(HostFunctions.indexIntoProblem(0, 1, "category"));
        assertNull(HostFunctions.indexIntoProblem(9, 10, "recipe"));
    }

    @Test
    void anIndexPastTheCountIsRefusedAndTheMessageNamesTheRange() {
        String problem = HostFunctions.indexIntoProblem(10, 10, "recipe");
        assertTrue(problem.contains("whole number from 0 to 9"), problem);
        assertTrue(problem.contains("and was 10.0"), problem);
    }

    @Test
    void anIndexThatIsNegativeFractionalOrHugeIsRefused() {
        assertTrue(HostFunctions.indexIntoProblem(-1, 10, "slot").contains("whole number"));
        assertTrue(HostFunctions.indexIntoProblem(1.5, 10, "slot").contains("whole number"));
        assertTrue(HostFunctions.indexIntoProblem(Double.NaN, 10, "slot").contains("whole number"));
        assertTrue(HostFunctions.indexIntoProblem(1e12, 10, "slot").contains("whole number"));
    }

    @Test
    void aCategoryWithNothingInItSaysSoRatherThanNamingAnEmptyRange() {
        assertEquals(
                "There is no recipe to read: there are none.",
                HostFunctions.indexIntoProblem(0, 0, "recipe"));
    }

    @Test
    void everyValueNameTheScreenDrawsIsAcceptedAndAnotherIsRefused() {
        List<String> names =
                Arrays.asList(
                        "experience",
                        "cooking_time",
                        "burn_time",
                        "chance",
                        "shapeless",
                        "brewing_steps");
        for (String name : names) {
            assertNull(HostFunctions.recipeValueNameProblem(name), name);
        }
        String problem = HostFunctions.recipeValueNameProblem("durability");
        assertTrue(problem.contains("burn_time"), problem);
        assertTrue(problem.contains("and was durability."), problem);
    }

    @Test
    void aCategoryAndRecipeAreCheckedInThatOrder() {
        String category = HostFunctions.recipeProblem(2, 0, 2, 5);
        assertTrue(category.contains("category"), category);

        String recipe = HostFunctions.recipeProblem(1, 5, 2, 5);
        assertTrue(recipe.contains("recipe"), recipe);

        assertNull(HostFunctions.recipeProblem(1, 4, 2, 5));
    }

    @Test
    void aSlotIsCheckedOnlyOnceItsCategoryAndRecipeNameAnEntry() {
        String category = HostFunctions.recipeSlotProblem(2, 0, 0, 2, 5, 3);
        assertTrue(category.contains("category"), category);

        String recipe = HostFunctions.recipeSlotProblem(1, 5, 0, 2, 5, 3);
        assertTrue(recipe.contains("recipe"), recipe);

        String slot = HostFunctions.recipeSlotProblem(1, 0, 3, 2, 5, 3);
        assertTrue(slot.contains("slot"), slot);

        assertNull(HostFunctions.recipeSlotProblem(1, 0, 2, 2, 5, 3));
    }

    @Test
    void aCountedCategoryWithNoTitleIsALoaderDefectThatSaysSo() {
        String problem = HostFunctions.recipeCategoryAnswerMissing(1.0, 3, "layout");
        assertTrue(problem.contains("The category at index 1 has no layout"), problem);
        assertTrue(problem.contains("although the loader counts 3 categories."), problem);
    }

    @Test
    void aCategoryTheLoaderAnsweredIsAccepted() {
        assertNull(HostFunctions.recipeCategoryAnswerProblem("Crafting", 0.0, 3, "name"));
        assertNull(HostFunctions.recipeCategoryAnswerProblem("crafting", 1.0, 3, "layout"));
    }

    @Test
    void aCategoryTheLoaderLeftUnansweredNamesWhatIsMissing() {
        String problem = HostFunctions.recipeCategoryAnswerProblem(null, 2.0, 3, "name");
        assertTrue(problem.contains("The category at index 2 has no name"), problem);
    }
}
